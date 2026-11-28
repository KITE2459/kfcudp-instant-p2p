package kfc.udp.client.moderation;

import kfc.udp.client.chatguard.ChatContext;
import kfc.udp.client.chatguard.ChatProof;
import kfc.udp.client.chatguard.ChatShield;
import kfc.udp.client.hostlog.BookSnapshot;
import kfc.udp.client.hostlog.SignSnapshot;
import kfc.udp.client.room.SessionRoster;
import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.util.JsonFiles;
import kfc.udp.client.util.P2PConfig;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import kfc.udp.client.KfcudpClient;
import kfc.udp.client.quic.QuicBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 플레이어 신고 — 서버(/api/v1/report)로 보낸다. 신고 시점의 앞 5분 채팅과, 신고한 뒤 1분간의 채팅을 맥락으로 함께 보낸다.
 * <p>
 * 뒤 1분을 모으려고 신고는 <b>1분 뒤에</b> 나간다. 그 사이 방을 나가면(접속이 바뀌면 채팅 기록이 비워진다)
 * {@link #flushAll()} 이 모인 만큼만 바로 보낸다. 채팅은 이 모드가 보내는 값이라 서버는 증거가 아니라 참고 자료로만 쓴다.
 * 서버가 같은 방에 함께 있었던 사람인지 저널로 확인해서, 아니면 거절한다.
 */
public final class ReportClient {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-report");
    static final long BEFORE_MS = 5 * 60_000L;
    static final long AFTER_MS = 60_000L;
    private static final int MAX_LINES = 100;
    /** 신고에 붙이는 서명 증거 줄 수(서버 상한과 같다) — 대상이 한 말 중 가장 최근 것부터. */
    private static final int MAX_PROOFS = 8;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final ScheduledExecutorService POOL = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "instant-p2p-report");
        t.setDaemon(true);
        return t;
    });
    private static final List<Pending> pending = new ArrayList<>();
    /** 같은 사람·같은 방은 10분에 한 번만 신고한다(서버와 같은 규칙) — 두 번째는 서버까지 가지 않고 바로 알려 준다. */
    private static final java.util.Map<String, Long> submitted = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long DUP_MS = 10 * 60_000L;
    /** 방을 나온 사람을 신고할 때 가져오는 이전 채팅 — 그 사람을 마지막으로 본 시각의 앞 15분·뒤 2분. */
    private static final long PAST_BEFORE_MS = 15 * 60_000L, PAST_AFTER_MS = 2 * 60_000L;

    private ReportClient() {}

    private static final class Pending {
        final String target, code, category, text;
        final long at;
        final List<ChatContext.Line> before;
        ScheduledFuture<?> timer;
        List<ChatContext.Line> after; // freeze 로 한 번만 정해진다
        boolean done;
        boolean past; // 방을 나온 뒤의 신고 — 이전 채팅만 보낸다
        JsonArray signs; // 신고를 누른 순간 주변 간판 글(SignSnapshot) — 신고는 1분 뒤에 나가므로 누를 때 미리 읽어 둔다
        JsonArray books; // 같은 순간에 볼 수 있던 책(BookSnapshot)

        Pending(String target, String code, String category, String text, long at, List<ChatContext.Line> before) {
            this.target = target; this.code = code; this.category = category; this.text = text; this.at = at; this.before = before;
        }

        synchronized void freeze() {
            if (after == null) after = ChatContext.window(at, at + AFTER_MS, code);
        }

        void post() {
            synchronized (this) {
                if (done) return;
                done = true;
            }
            synchronized (pending) { pending.remove(this); }
            try {
                send(this);
            } catch (Exception e) {
                LOG.warn("[report] 전송 실패: {}", e.toString());
                tell("instant-p2p.report.msg.failed", e.getClass().getSimpleName());
            }
        }
    }

    public static void tellNoRoom() { tell("instant-p2p.report.msg.no_room"); }

    /**
     * 방 목록에서 <b>방 자체</b>를 신고한다(분류 title) — 방장이 신고 대상이고 채팅은 보내지 않는다. 서버가 그 방의 호스트·제목 이력·접속 기록을 직접 보고
     * 신고 때의 모습을 고정해 두므로(roomsnap.go) 신고하는 사이 제목이 바뀌어도 확인된다. 방 목록에 보이던 제목도 참고로 같이 보낸다(서버 값이 우선).
     */
    public static void submitRoom(String hostUuid, String code, String seenTitle, String text) {
        long now = System.currentTimeMillis();
        submitted.values().removeIf(t -> now - t > DUP_MS);
        if (submitted.putIfAbsent(hostUuid + "|" + code, now) != null) {
            tell("instant-p2p.report.msg.duplicate");
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("target", hostUuid);
        o.addProperty("code", code);
        o.addProperty("category", "title");
        o.addProperty("text", text == null ? "" : text.trim());
        o.addProperty("seen_title", seenTitle == null ? "" : seenTitle);
        o.addProperty("at", now);
        o.addProperty("past", false);
        o.add("chat", new JsonArray());
        JsonArray roomSigns = SignSnapshot.capture(); // 방 목록 화면이면 월드가 없어 비어 있다
        if (roomSigns.size() > 0) o.add("signs", roomSigns);
        JsonArray roomBooks = BookSnapshot.capture();
        if (roomBooks.size() > 0) o.add("books", roomBooks);
        tell("instant-p2p.report.msg.sending_past");
        POOL.execute(() -> {
            try {
                if (MojangAuth.ensureToken() == null) {
                    tell("instant-p2p.report.msg.auth");
                    return;
                }
                postReport(o);
            } catch (Exception e) {
                LOG.warn("[report] 전송 실패: {}", e.toString());
                tell("instant-p2p.report.msg.failed", e.getClass().getSimpleName());
            }
        });
    }

    private static final Set<String> observed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * 접속한 방의 서버가 서명 없는 플레이어 채팅을 내보냈다 — 서버에 알린다(방마다 한 번). 서버는 이걸 <b>관리자 신호로만</b> 쓰고 자동 조치는 하지 않는다.
     * 방장은 보내지 않는다(자기 서버이므로).
     */
    public static void observeUnsigned(String room) {
        if (room == null || KfcudpClient.activeRoomCode() != null || QuicBridge.joinedRoomCode() == null) return;
        if (observed.size() > 64) observed.clear();
        if (!observed.add(room)) return;
        POOL.execute(() -> {
            try {
                String token = MojangAuth.ensureToken();
                if (token == null) return;
                HttpRequest req = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/observe")))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"code\":\"" + room + "\",\"kind\":\"unsigned\"}"))
                        .build();
                HTTP.send(req, HttpResponse.BodyHandlers.discarding());
            } catch (Exception e) {
                LOG.debug("[report] observe 전송 실패: {}", e.toString());
            }
        });
    }

    private static final java.util.Map<String, Long> shieldSent = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 실시간 보호 규칙(ChatShield)에 걸려 전달하지 않은 채팅의 <b>서명 증거</b>를 서버에 낸다 — 방장이 신고자가 되어 조용히 보낸다(채팅에 알리지 않는다).
     * 서버는 Mojang 서명을 확인한 줄만 인정하고 같은 엄격한 규칙으로 다시 판단한다(방장이 지어낼 수 없다). 서명이 없거나 증거를 못 만들면 보내지 않는다.
     * 같은 사람은 1분에 한 번만(막힌 줄을 계속 다시 보내도 신고가 쌓이지 않게).
     */
    public static void submitShield(java.util.UUID target, Object message, Object profile) {
        String code = KfcudpClient.activeRoomCode();
        if (message == null || code == null) return;
        long now = System.currentTimeMillis();
        shieldSent.values().removeIf(t -> now - t > 60_000L);
        if (shieldSent.putIfAbsent(target.toString(), now) != null) return;
        Runnable capture = () -> { // 증거는 게임(클라이언트) 스레드에서 뽑는다
            ChatProof.Proof pr = ChatProof.capture(message, profile);
            if (pr == null || pr.signed() == null) return;
            POOL.execute(() -> {
                try {
                    String token = MojangAuth.ensureToken();
                    if (token == null) return;
                    JsonObject o = new JsonObject();
                    o.addProperty("target", target.toString());
                    o.addProperty("code", code);
                    o.addProperty("category", "illegal");
                    o.addProperty("text", "auto-shield");
                    o.addProperty("at", now);
                    o.addProperty("past", false);
                    o.add("chat", new JsonArray());
                    JsonObject p = new JsonObject();
                    p.addProperty("t", now);
                    p.addProperty("signed", pr.signed());
                    p.addProperty("sig", pr.sig());
                    p.addProperty("key", pr.key());
                    p.addProperty("ksig", pr.ksig());
                    p.addProperty("kexp", pr.kexp());
                    JsonArray proofs = new JsonArray();
                    proofs.add(p);
                    o.add("proofs", proofs);
                    HttpRequest req = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/report")))
                            .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(o.toString())).build();
                    HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                    LOG.debug("[shield] 증거 제출 HTTP {}", res.statusCode());
                } catch (Exception e) {
                    LOG.debug("[shield] 증거 제출 실패: {}", e.toString());
                }
            });
        };
        //? if >=26.1 {
        /*net.minecraft.client.Minecraft.getInstance().execute(capture);
        *///?} else {
        net.minecraft.client.MinecraftClient.getInstance().execute(capture);
        //?}
    }

    private static final java.nio.file.Path RESULTS_SEEN = java.nio.file.Path.of("config", "instant-p2p", "report_results_seen.txt");
    private static final java.util.concurrent.atomic.AtomicBoolean resultsChecked = new java.util.concurrent.atomic.AtomicBoolean();

    /**
     * 내가 낸 신고 중 새로 결정된 것의 결과(조치됨/기각됨 개수)를 서버에서 읽어 알린다 — 게임을 켠 뒤 처음 월드에 들어갔을 때 한 번만(폴링 없음).
     * 신고가 쓰였는지 알 수 있어야 사람들이 신고를 믿고 쓰고, 같은 일을 되풀이해 신고하지 않는다. 사람 이름·내용은 오지 않는다.
     */
    public static void checkResultsOnce(java.util.function.BiConsumer<Integer, Integer> then) {
        if (!resultsChecked.compareAndSet(false, true)) return;
        POOL.execute(() -> {
            try {
                String token = MojangAuth.ensureToken();
                if (token == null) { resultsChecked.set(false); return; } // 아직 로그인 전 — 다음에 다시
                long since = 0;
                try { since = Long.parseLong(java.nio.file.Files.readString(RESULTS_SEEN).trim()); } catch (Exception ignored) {}
                HttpRequest req = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/report/results?since=" + since)))
                        .timeout(Duration.ofSeconds(10)).GET().build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() != 200) return;
                JsonArray arr = com.google.gson.JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonArray("results");
                int acted = 0, dismissed = 0;
                long newest = since;
                for (var e : arr) {
                    JsonObject o = e.getAsJsonObject();
                    if ("acted".equals(o.get("result").getAsString())) acted++; else dismissed++;
                    newest = Math.max(newest, o.get("at").getAsLong());
                }
                if (arr.size() == 0) return;
                JsonFiles.writeText(RESULTS_SEEN, Long.toString(newest));
                then.accept(acted, dismissed);
            } catch (Exception e) {
                LOG.debug("[report] 신고 결과 확인 실패: {}", e.toString());
            }
        });
    }

    /** 지금 있는 방의 코드 — 내가 방장이면 내 방, 접속자면 접속한 방. 방에 없으면 null. */
    public static String roomCode() {
        String c = KfcudpClient.activeRoomCode();
        return c != null ? c : QuicBridge.joinedRoomCode();
    }

    /** 이 사람을 신고할 수 있는지 — 지금 같은 방에 있거나, 최근에 같이 있었던 기록(방 코드)이 있어야 한다. */
    public static boolean canReport(String targetUuid) {
        if (roomCode() != null && SessionRoster.isOnline(targetUuid)) return true;
        SessionRoster.Recent r = SessionRoster.get(targetUuid);
        return r != null && r.room() != null;
    }

    /**
     * 신고한다. 그 사람이 지금 같은 방에 있으면 신고를 누른 앞 5분 + 뒤 1분의 채팅을 보내고(뒤 1분을 모으느라 1분 뒤에 나간다),
     * 이미 나간 사람(최근 플레이어)이면 <b>그 사람을 마지막으로 본 시각 앞의 채팅</b>을 바로 보낸다 — 방을 나온 뒤라 그 뒤의 채팅은 없다.
     */
    public static void submit(String targetUuid, String category, String text) {
        boolean live = roomCode() != null && SessionRoster.isOnline(targetUuid);
        SessionRoster.Recent rec = SessionRoster.get(targetUuid);
        String code = live ? roomCode() : (rec != null ? rec.room() : null);
        if (code == null) {
            tell("instant-p2p.report.msg.no_room");
            return;
        }
        long now = System.currentTimeMillis();
        submitted.values().removeIf(t -> now - t > DUP_MS);
        if (submitted.putIfAbsent(targetUuid + "|" + code, now) != null) {
            tell("instant-p2p.report.msg.duplicate");
            return;
        }
        String body = text == null ? "" : text.trim();
        if (live) {
            Pending p = new Pending(targetUuid, code, category, body, now, ChatContext.window(now - BEFORE_MS, now, code));
            p.signs = SignSnapshot.capture();
            p.books = BookSnapshot.capture();
            synchronized (pending) { pending.add(p); }
            p.timer = POOL.schedule(() -> { p.freeze(); p.post(); }, AFTER_MS, TimeUnit.MILLISECONDS);
            tell("instant-p2p.report.msg.queued");
        } else {
            long at = rec.lastSeen();
            Pending p = new Pending(targetUuid, code, category, body, at, ChatContext.window(at - PAST_BEFORE_MS, at + PAST_AFTER_MS, code));
            p.past = true;
            p.signs = SignSnapshot.capture();
            p.books = BookSnapshot.capture();
            p.after = List.of();
            synchronized (pending) { pending.add(p); }
            POOL.execute(p::post);
            tell("instant-p2p.report.msg.sending_past");
        }
    }

    /** 채팅 기록을 비우기 직전에 부른다 — 기다리던 신고를 지금 보낸다(뒤 1분을 못 채워도 모인 만큼). */
    public static void flushAll() {
        List<Pending> list;
        synchronized (pending) { list = new ArrayList<>(pending); }
        for (Pending p : list) {
            p.freeze(); // 비우기 전에 지금 버퍼에서 잡아 둔다
            if (p.timer != null) p.timer.cancel(false);
            POOL.execute(p::post);
        }
    }

    private static void send(Pending p) throws Exception {
        String token = MojangAuth.ensureToken();
        if (token == null) {
            tell("instant-p2p.report.msg.auth");
            return;
        }
        List<ChatContext.Line> all = new ArrayList<>(p.before);
        all.addAll(p.after != null ? p.after : List.of());
        all.sort(Comparator.comparingLong(ChatContext.Line::t));
        Set<String> seen = new HashSet<>();
        all.removeIf(l -> !seen.add(l.t() + "|" + l.text()));
        if (all.size() > MAX_LINES) all = all.subList(all.size() - MAX_LINES, all.size());

        JsonObject o = new JsonObject();
        o.addProperty("target", p.target);
        o.addProperty("code", p.code);
        o.addProperty("category", p.category);
        o.addProperty("text", p.text);
        o.addProperty("at", p.at);
        o.addProperty("past", p.past);
        JsonArray chat = new JsonArray();
        for (ChatContext.Line l : all) {
            JsonObject c = new JsonObject();
            c.addProperty("t", l.t());
            c.addProperty("from", l.from());
            c.addProperty("line", l.text());
            chat.add(c);
        }
        o.add("chat", chat);
        // 대상이 한 말의 마인크래프트 서명 — 서버가 Mojang 서명까지 확인하므로 신고자가 지어낼 수 없다(서명이 꺼진 방이면 없다)
        JsonArray proofs = new JsonArray();
        for (int i = all.size() - 1; i >= 0 && proofs.size() < MAX_PROOFS; i--) {
            ChatContext.Line l = all.get(i);
            if (l.proof() == null || l.uuid() == null || !l.uuid().replace("-", "").equalsIgnoreCase(p.target.replace("-", ""))) continue;
            JsonObject pr = new JsonObject();
            pr.addProperty("t", l.t());
            pr.addProperty("signed", l.proof().signed());
            pr.addProperty("sig", l.proof().sig());
            pr.addProperty("key", l.proof().key());
            pr.addProperty("ksig", l.proof().ksig());
            pr.addProperty("kexp", l.proof().kexp());
            proofs.add(pr);
        }
        if (!proofs.isEmpty()) o.add("proofs", proofs);
        if (p.signs != null && p.signs.size() > 0) o.add("signs", p.signs);
        if (p.books != null && p.books.size() > 0) o.add("books", p.books);
        postReport(o);
    }

    /** 신고 JSON 을 서버로 보내고 결과를 채팅에 알린다. */
    private static void postReport(JsonObject o) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/report")))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(o.toString()))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        String body = res.body() == null ? "" : res.body();
        switch (res.statusCode()) {
            case 200 -> tell(body.contains("\"duplicate\":true") ? "instant-p2p.report.msg.duplicate" : "instant-p2p.report.msg.sent");
            case 401 -> tell("instant-p2p.report.msg.auth");
            case 403 -> tell("instant-p2p.report.msg.banned");
            case 422 -> tell("instant-p2p.report.msg.no_shared_room");
            case 429 -> tell("instant-p2p.report.msg.rate");
            default -> tell("instant-p2p.report.msg.failed", "HTTP " + res.statusCode());
        }
    }

    // 화면(클라이언트 스레드)에서 한 줄 알린다 — 워커 스레드에서 불러도 된다.
    //? if >=26.1 {
    /*private static void tell(String key, Object... args) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(key, args));
        });
    }
    *///?} else {
    private static void tell(String key, Object... args) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendMessage(net.minecraft.text.Text.translatable(key, args), false);
        });
    }
    //?}
}
