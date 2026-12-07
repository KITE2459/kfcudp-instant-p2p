package kfc.udp.core.hostlog;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import kfc.udp.core.HostBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 방장(=서버) 쪽에서만 알 수 있는 사건을 서버로 보내는 기록의 입구 — 이 모드로 연 방이면 공개 방이든 초대 코드 방이든 보낸다(약관 5-1 "공방·초방 동일").
 * 접속자 클라이언트로는 알 수 없는 것, 곧 <b>누가</b> 표지판을 고쳤고 책을 썼거나 서명했는지(작성자) 등을 채우려는 것이다. 기록하는 것: 채팅(실시간 보호 규칙에 막힌 줄도 표시해서), 표지판 수정, 책 쓰기·서명,
 * 접속·퇴장, 명령어(귓속말 같은 채팅성 명령은 본문까지), 블록 부수기·놓기(청크별 1분 요약), 보관함 열기, 플레이어 사망, 그리고 30초마다 하트비트(기록 기능이 살아 있다는 표시 — 서버가 조용한 방장을 표시한다).
 * <p>
 * 방장 모드는 조작될 수 있으므로 이 기록은 증거가 아니라 <b>참고 자료</b>다. 대신 일어나는 즉시 서버로 보내고(쌓아 두지 않는다), 기록마다 앞 기록의 해시를 이어 붙인 해시 체인으로 보내서
 * 서버에 이미 도착한 기록은 나중에 고칠 수 없고 중간에 빼거나 끼워 넣으면 체인이 끊겨 드러난다({@code QuicHost.sendHostLog}, 서버 hostlog.go).
 * 방장이 처음부터 거짓을 보내는 것은 막지 못한다 — 접속자 쪽 증거(서명 채팅, 신고자의 표지판·책)와 모순되는지로만 드러난다.
 * 이 클래스는 게임 타입을 쓰지 않는다 — 클라이언트 모드·서버 어댑터(Fabric·Paper)·Velocity 가 같은 코드를 쓴다. 방이 열려 있는지와 기록을 어디로 보낼지는
 * {@link #setActive}·{@link #setSink} 로 바꾼다(기본: 코어의 방장 연결이 열려 있으면 {@link HostBridge#hostLog} 로). Velocity 뒤의 백엔드는 sink 를 프록시로
 * 보내는 쪽으로 바꾸고 하트비트를 끈다({@link #setHeartbeat}) — 방 열기·하트비트·기록 전송은 프록시만 한다.
 */
public final class HostEventLog {

    private HostEventLog() {}

    private static final Object lock = new Object();
    private static volatile BooleanSupplier active = HostBridge::isHosting;
    private static volatile Consumer<String> sink = HostBridge::hostLog;
    private static volatile boolean heartbeat = true;

    /** 지금 기록을 보내도 되는 방인가 — 클라이언트는 "이 모드로 연 방", 서버 어댑터는 "터널이 열려 있다"(기본). */
    public static void setActive(BooleanSupplier a) { active = a; }

    /** 기록(JSON 한 줄)을 어디로 보낼지 — 기본은 방장 연결(해시 체인에 올려 서버로). Velocity 뒤의 백엔드는 프록시로 넘기는 함수를 건다. */
    public static void setSink(Consumer<String> s) { sink = s; }

    /** 하트비트를 보낼지 — Velocity 뒤의 백엔드는 끈다(하트비트는 프록시가 한다). */
    public static void setHeartbeat(boolean on) { heartbeat = on; }
    private static ScheduledExecutorService timer;
    private static int tickCount = 0;

    /** 한 번만 부른다(KfcudpClient 초기화) — 하트비트(30초)와 블록 요약(60초)을 내보낸다. */
    public static void start() {
        synchronized (lock) {
            if (timer != null) return;
            timer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "instant-p2p-hostlog");
                t.setDaemon(true);
                return t;
            });
            timer.scheduleAtFixedRate(() -> {
                try {
                    tick();
                } catch (RuntimeException ignored) {
                }
            }, 5, 30, TimeUnit.SECONDS); // 첫 하트비트는 5초 뒤 — 서버는 방을 연 직후 잠깐만 하트비트 없이 목록에 올려 둔다
        }
    }

    private static void tick() {
        if (!active.getAsBoolean()) {
            synchronized (lock) {
                blocks.clear();
            }
            return;
        }
        if (heartbeat) beatNow();
        if (++tickCount % 2 == 0) flushBlocks();
    }

    /** 하트비트를 지금 한 번 보낸다 — 방을 연 직후에 부른다. 타이머는 게임을 켠 때부터 30초 주기라 방 연 뒤 첫 하트비트가 최대 30초 늦을 수 있고, 서버는 20초 안에 안 오면 공개 방 목록에서 내렸다. */
    public static void beatNow() {
        JsonObject hb = new JsonObject();
        hb.addProperty("k", "hb");
        sink.accept(hb.toString());
    }

    // 분당 한도 — 명령어처럼 사람이 많이 만들 수 있는 사건이 서버의 방당 한도를 다 쓰지 않게(넘치는 건 버린다)
    private static long cmdWindow = 0;
    private static int cmdCount = 0;
    private static final Map<String, Long> openSeen = new HashMap<>();

    private static String dimId(String s) {
        int i = s.lastIndexOf(" / ");
        if (i >= 0) s = s.substring(i + 3);
        int j = s.indexOf(']');
        return j >= 0 ? s.substring(0, j) : s;
    }

    private static String clip(String s, int n) {
        return s == null ? "" : (s.length() > n ? s.substring(0, n) : s);
    }

    private static void emit(JsonObject ev) {
        if (!active.getAsBoolean()) return;
        noteChat(ev);
        sink.accept(ev.toString());
    }

    // 최근 채팅 — 신고 교차 확인(서버가 chatquery 로 묻는다)에 서버 어댑터·프록시가 답하려고 메모리에만 든다(디스크·외부 전송 없음).
    private static final int RECENT_MAX = 600;
    private static final long RECENT_KEEP_MS = 30 * 60_000L;
    private static final java.util.ArrayDeque<long[]> recentAt = new java.util.ArrayDeque<>();
    private static final java.util.ArrayDeque<String[]> recentLine = new java.util.ArrayDeque<>();

    private static void noteChat(JsonObject ev) {
        try {
            if (!ev.has("k") || !"chat".equals(ev.get("k").getAsString()) || ev.has("blocked") || !ev.has("msg")) return; // 막힌 줄은 다른 사람에게 가지 않았다
            long now = System.currentTimeMillis();
            String nick = ev.has("nick") ? ev.get("nick").getAsString() : "";
            synchronized (recentAt) {
                recentAt.addLast(new long[]{now});
                recentLine.addLast(new String[]{nick, ev.get("msg").getAsString()});
                while (recentAt.size() > RECENT_MAX || (!recentAt.isEmpty() && now - recentAt.peekFirst()[0] > RECENT_KEEP_MS)) {
                    recentAt.pollFirst();
                    recentLine.pollFirst();
                }
            }
        } catch (RuntimeException ignored) {
        }
    }

    /** 신고 교차 확인 답 — [fromMs, toMs] 의 채팅 JSON 배열(최근 150줄, 한 줄 200자까지; 클라이언트 모드의 QuicBridge.chatWindowJson 과 같은 모양). */
    public static String chatWindowJson(long fromMs, long toMs) {
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        synchronized (recentAt) {
            java.util.Iterator<long[]> t = recentAt.iterator();
            java.util.Iterator<String[]> l = recentLine.iterator();
            while (t.hasNext()) {
                long at = t.next()[0];
                String[] line = l.next();
                if (at < fromMs || at > toMs) continue;
                JsonObject o = new JsonObject();
                o.addProperty("t", at);
                o.addProperty("from", line[0]);
                o.addProperty("line", clip(line[1], 200));
                arr.add(o);
                if (arr.size() > 150) arr.remove(0);
            }
        }
        return arr.toString();
    }

    private static final java.util.Set<String> FORWARD_KINDS = java.util.Set.of("chat", "cmd", "blocks", "open", "sbreak", "death", "sign", "anvil", "book");
    private static long fwdWindow = 0;
    private static int fwdCount = 0;
    private static final int FORWARD_PER_MIN = 1500;

    /**
     * Velocity 뒤의 백엔드 서버가 보낸 기록 한 건(JSON)을 받아 이 방(프록시의 방장 연결)의 기록으로 올린다 — 모르는 종류·깨진 JSON·너무 긴 것은 버리고,
     * 접속·퇴장·하트비트는 프록시가 직접 만들므로 받지 않는다. 백엔드는 믿을 수 있는 서버지만(프록시 뒤) 분당 상한을 두어 한 곳이 방의 한도를 다 쓰지 않게 한다.
     */
    public static void forward(String json) {
        try {
            if (json == null || json.length() > 4096 || !active.getAsBoolean()) return;
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (!o.has("k") || !FORWARD_KINDS.contains(o.get("k").getAsString()) || !o.has("by")) return;
            long now = System.currentTimeMillis();
            synchronized (lock) {
                if (now - fwdWindow > 60_000) {
                    fwdWindow = now;
                    fwdCount = 0;
                }
                if (++fwdCount > FORWARD_PER_MIN) return;
            }
            noteChat(o);
            sink.accept(o.toString());
        } catch (RuntimeException ignored) { // 남이 보낸 값 — 이상하면 버린다
        }
    }

    /** 방장 외 접속자가 들어왔다/나갔다. */
    public static void join(String uuid, String nick) {
        simple("join", uuid, nick);
    }

    public static void leave(String uuid, String nick) {
        simple("leave", uuid, nick);
    }

    private static void simple(String kind, String uuid, String nick) {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("k", kind);
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }

    // 분당 채팅 한도 — 서버의 방당 한도(hostlog.go hostLogPerMin)를 채팅이 다 써서 표지판·책 같은 다른 기록이 버려지지 않게
    private static long chatWindow = 0;
    private static int chatCount = 0;
    private static final int CHAT_PER_MIN = 120;

    /** 플레이어 채팅 한 줄 — blocked 는 실시간 보호 규칙(ChatGuard)에 막혀 다른 사람에게 전달되지 않은 줄. 분당 {@value #CHAT_PER_MIN}줄까지. */
    public static void chat(String uuid, String nick, String text, boolean blocked) {
        try {
            if (text == null || text.isBlank()) return;
            long now = System.currentTimeMillis();
            synchronized (lock) {
                if (now - chatWindow > 60_000) {
                    chatWindow = now;
                    chatCount = 0;
                }
                if (++chatCount > CHAT_PER_MIN) return;
            }
            JsonObject o = new JsonObject();
            o.addProperty("k", "chat");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("msg", clip(text, 256));
            if (blocked) o.addProperty("blocked", true);
            emit(o);
        } catch (RuntimeException ignored) { // 기록 때문에 채팅이 멈추면 안 된다
        }
    }

    /** 플레이어가 명령어를 보냈다 — 귓속말(/msg 등) 같은 채팅성 명령도 본문까지 남긴다(공방·초방 채팅 수집, 꼴드 2026-11-20). 분당 {@value #CMD_PER_MIN}건까지. */
    private static final int CMD_PER_MIN = 40;

    public static void command(String uuid, String nick, String command) {
        try {
            String c = command == null ? "" : command.strip();
            if (c.startsWith("/")) c = c.substring(1);
            if (c.isEmpty()) return;
            int sp = c.indexOf(' ');
            String head = (sp < 0 ? c : c.substring(0, sp)).toLowerCase(java.util.Locale.ROOT);
            if (head.startsWith("minecraft:")) head = head.substring("minecraft:".length());
            String arg = sp < 0 ? "" : c.substring(sp + 1);
            long now = System.currentTimeMillis();
            synchronized (lock) {
                if (now - cmdWindow > 60_000) {
                    cmdWindow = now;
                    cmdCount = 0;
                }
                if (++cmdCount > CMD_PER_MIN) return;
            }
            JsonObject o = new JsonObject();
            o.addProperty("k", "cmd");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("cmd", clip(head, 32));
            o.addProperty("arg", clip(arg, 256));
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }

    /** 보관함(상자 등)을 열었다 — 같은 사람이 같은 자리를 10초 안에 다시 열면 한 번만. */
    public static void open(String uuid, String nick, String dim, int x, int y, int z, String block) {
        try {
            long now = System.currentTimeMillis();
            String key = uuid + "|" + dim + "|" + x + "," + y + "," + z;
            synchronized (lock) {
                Long last = openSeen.get(key);
                if (last != null && now - last < 10_000) return;
                if (openSeen.size() > 500) openSeen.clear();
                openSeen.put(key, now);
            }
            JsonObject o = new JsonObject();
            o.addProperty("k", "open");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("d", dimId(dim));
            o.addProperty("x", x);
            o.addProperty("y", y);
            o.addProperty("z", z);
            o.addProperty("block", clip(block, 48));
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }

    /** 표지판·독서대를 부쉈다 — 서버가 "그 글이 치워졌다"를 알아 격리를 풀 수 있게. */
    public static void signBroken(String uuid, String nick, String dim, int x, int y, int z) {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("k", "sbreak");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("d", dimId(dim));
            o.addProperty("x", x);
            o.addProperty("y", y);
            o.addProperty("z", z);
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }

    /** 플레이어가 죽었다 — killer 는 죽인 쪽이 플레이어일 때의 UUID, kname 은 플레이어면 "player", 아니면 개체 종류. */
    public static void death(String uuid, String nick, String dim, int x, int y, int z, String killer, String kname) {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("k", "death");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("d", dimId(dim));
            o.addProperty("x", x);
            o.addProperty("y", y);
            o.addProperty("z", z);
            if (killer != null) o.addProperty("killer", killer);
            o.addProperty("kname", clip(kname, 40));
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }

    // ── 블록 부수기·놓기: 청크별로 모아 1분마다 요약으로 내보낸다(블록 하나하나는 양이 너무 많다)
    private static final class Agg {
        String uuid, nick, dim;
        int cx, cz, broke, placed;
        final Map<String, Integer> kinds = new HashMap<>();
    }

    private static final Map<String, Agg> blocks = new HashMap<>();

    public static void block(String uuid, String nick, String dim, int x, int y, int z, boolean placed, String blockId) {
        try {
            if (!active.getAsBoolean()) return;
            String d = dimId(dim);
            int cx = x >> 4, cz = z >> 4;
            String key = uuid + "|" + d + "|" + cx + "," + cz;
            synchronized (lock) {
                Agg a = blocks.get(key);
                if (a == null) {
                    if (blocks.size() >= 500) return;
                    a = new Agg();
                    a.uuid = uuid;
                    a.nick = nick;
                    a.dim = d;
                    a.cx = cx;
                    a.cz = cz;
                    blocks.put(key, a);
                }
                if (placed) a.placed++; else a.broke++;
                if (a.kinds.size() < 20 || a.kinds.containsKey(blockId)) a.kinds.merge(blockId, 1, Integer::sum);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static void flushBlocks() {
        List<Agg> out;
        synchronized (lock) {
            out = new ArrayList<>(blocks.values());
            blocks.clear();
        }
        for (Agg a : out) {
            JsonObject o = new JsonObject();
            o.addProperty("k", "blocks");
            o.addProperty("by", a.uuid);
            o.addProperty("nick", clip(a.nick, 32));
            o.addProperty("d", a.dim);
            o.addProperty("cx", a.cx);
            o.addProperty("cz", a.cz);
            o.addProperty("broke", a.broke);
            o.addProperty("placed", a.placed);
            JsonArray top = new JsonArray();
            a.kinds.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(3)
                    .forEach(e -> top.add(clip(e.getKey(), 40) + " x" + e.getValue()));
            o.add("top", top);
            emit(o);
        }
    }

    /** 표지판 글이 바뀌었다 — before/after 는 앞·뒤 면 글을 합친 것(SignSnapshot.signText). 바뀐 게 없으면 기록하지 않는다. */
    public static void sign(String uuid, String nick, String dim, int x, int y, int z, String before, String after) {
        try {
            String b = before == null ? "" : before, a = after == null ? "" : after;
            if (b.equals(a)) return;
            JsonObject o = new JsonObject();
            o.addProperty("k", "sign");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("d", dimId(dim));
            o.addProperty("x", x);
            o.addProperty("y", y);
            o.addProperty("z", z);
            o.addProperty("before", clip(b, 512));
            o.addProperty("after", clip(a, 512));
            emit(o);
        } catch (RuntimeException ignored) { // 기록 때문에 게임이 멈추면 안 된다
        }
    }

    /** 모루로 아이템 이름을 바꿨다(결과물을 꺼낼 때) — 이름이 그대로면(수리·마법 부여만) 남기지 않는다. 바닐라 이름 상한은 50자다. */
    public static void anvil(String uuid, String nick, String item, String before, String after) {
        try {
            if (before.equals(after)) return;
            JsonObject o = new JsonObject();
            o.addProperty("k", "anvil");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("item", clip(item, 48));
            o.addProperty("before", clip(before, 64));
            o.addProperty("after", clip(after, 64));
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }

    /** 책을 썼거나 서명했다 — beforeJson/afterJson 은 {@link BookSnapshot#describeStack} 의 결과(책이 아니면 빈 문자열). */
    public static void book(String uuid, String nick, int slot, String beforeJson, String afterJson) {
        try {
            String b = beforeJson == null ? "" : beforeJson, a = afterJson == null ? "" : afterJson;
            if (b.equals(a)) return;
            JsonObject o = new JsonObject();
            o.addProperty("k", "book");
            o.addProperty("by", uuid);
            o.addProperty("nick", clip(nick, 32));
            o.addProperty("slot", slot);
            if (!b.isEmpty()) o.add("before", JsonParser.parseString(b));
            if (!a.isEmpty()) o.add("after", JsonParser.parseString(a));
            emit(o);
        } catch (RuntimeException ignored) {
        }
    }
}
