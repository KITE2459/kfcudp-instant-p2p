package kfc.udp.client.chatguard;

import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.client.moderation.ReportClient;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 최근 채팅 — 신고할 때 그 앞뒤를 맥락으로 붙이려고 들고 있는다. <b>신고할 때가 아니면 어디로도 보내지 않는다.</b>
 * <ul>
 *   <li><b>이 모드의 방(초대 코드)에 들어가 있는 동안의 채팅만</b> 담고, 줄마다 그 방 코드를 적는다 — 다른 서버·싱글플레이 채팅은 담지 않고,
 *       신고·방장 확인에는 <b>그 방의 줄만</b> 쓴다(다른 곳에서 한 말이 섞여 올라가지 않게).</li>
 *   <li>방을 나온 뒤에도 "최근 플레이어"에서 신고할 수 있어야 해서 <b>이 PC 의 {@code config/instant-p2p/recent_chat.json} 에 3일간(최대 600줄)</b> 저장한다.
 *       한 줄은 256자까지만 담는다. 마인크래프트도 같은 채팅을 latest.log 에 남긴다.</li>
 *   <li>차단 화면의 "온라인 유저 갱신"은 나간 사람의 줄을 지운다({@link #removeFrom}).</li>
 * </ul>
 */
public final class ChatContext {

    /** uuid·proof 는 플레이어 채팅일 때만 있다 — proof 는 마인크래프트 서명 증거(ChatProof), 서명 없는 채팅이면 null. */
    public record Line(long t, String from, String text, String room, String uuid, ChatProof.Proof proof) {}

    private static final long KEEP_MS = 3L * 24 * 3600 * 1000;
    private static final int MAX_LINES = 600;
    private static final int MAX_TEXT = 256;
    /** 서명 증거는 줄마다 6KB 안팎이라 가장 최근 줄에만 둔다 — 파일이 수 MB 로 불지 않게. */
    private static final int MAX_PROOF_LINES = 150;
    private static final int SAVE_EVERY_TICKS = 600; // 30초
    private static final Path FILE = Path.of("config", "instant-p2p", "recent_chat.json");

    private static final ArrayDeque<Line> buf = new ArrayDeque<>();
    private static boolean loaded, dirty;
    private static int cooldown;

    private ChatContext() {}

    public static void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                add(sender == null ? "" : P2PBanManager.profileName(sender), message.getString(),
                        sender == null ? null : P2PBanManager.profileId(sender).toString(), ChatProof.capture(signedMessage, sender)));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) add("", message.getString(), null, null); // 액션바(overlay)는 채팅이 아니다
        });
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (--cooldown <= 0) {
                cooldown = SAVE_EVERY_TICKS;
                saveNow();
            }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(ChatContext::saveNow, "instant-p2p-chat-save"));
    }

    private static synchronized void add(String from, String text, String uuid, ChatProof.Proof proof) {
        String room = ReportClient.roomCode();
        if (room == null) return; // 이 모드의 방에 있을 때만 — 다른 서버·싱글플레이 채팅은 담지 않는다
        load();
        long now = System.currentTimeMillis();
        if (text.length() > MAX_TEXT) text = text.substring(0, MAX_TEXT);
        if (from.length() > 32) from = from.substring(0, 32);
        boolean unsigned = proof == ChatProof.UNSIGNED;
        buf.addLast(new Line(now, from, text, room, uuid, unsigned ? null : proof));
        dirty = true;
        if (unsigned) ReportClient.observeUnsigned(room); // 방장 서버가 서명 없는 플레이어 채팅을 내보낸다 — 서버에 신호(자동 조치 없음)
        while (buf.size() > MAX_LINES || (!buf.isEmpty() && now - buf.peekFirst().t() > KEEP_MS)) {
            buf.pollFirst();
        }
    }

    private static ChatProof.Proof readProof(JsonObject o) {
        if (!o.has("p")) return null;
        JsonObject p = o.getAsJsonObject("p");
        return new ChatProof.Proof(p.get("s").getAsString(), p.get("g").getAsString(), p.get("k").getAsString(),
                p.get("ks").getAsString(), p.get("e").getAsLong());
    }

    private static void writeProof(JsonObject o, ChatProof.Proof pr) {
        JsonObject p = new JsonObject();
        p.addProperty("s", pr.signed());
        p.addProperty("g", pr.sig());
        p.addProperty("k", pr.key());
        p.addProperty("ks", pr.ksig());
        p.addProperty("e", pr.kexp());
        o.add("p", p);
    }

    /** [fromMs, toMs] 안의 {@code room} 방 줄, 시간순. */
    public static synchronized List<Line> window(long fromMs, long toMs, String room) {
        load();
        List<Line> out = new ArrayList<>();
        for (Line l : buf) {
            if (l.t() >= fromMs && l.t() <= toMs && room != null && room.equals(l.room())) out.add(l);
        }
        return out;
    }

    /** 이 이름(소문자)들이 보낸 줄을 지운다 — 나간 사람을 명단에서 지울 때 같이 부른다. */
    public static synchronized void removeFrom(Set<String> lowerNames) {
        load();
        if (buf.removeIf(l -> !l.from().isEmpty() && lowerNames.contains(l.from().toLowerCase(Locale.ROOT)))) dirty = true;
        saveNow();
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(FILE)) return;
            JsonArray arr = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonArray();
            long cut = System.currentTimeMillis() - KEEP_MS;
            for (var el : arr) {
                JsonObject o = el.getAsJsonObject();
                long t = o.get("t").getAsLong();
                if (t >= cut) buf.addLast(new Line(t, o.get("f").getAsString(), o.get("x").getAsString(),
                        o.has("r") && !o.get("r").isJsonNull() ? o.get("r").getAsString() : null,
                        o.has("u") ? o.get("u").getAsString() : null, readProof(o)));
            }
            while (buf.size() > MAX_LINES) buf.pollFirst();
        } catch (Exception e) {
            // 깨진 파일은 무시하고 새로 쌓는다
        }
    }

    private static synchronized void saveNow() {
        if (!loaded || !dirty) return;
        dirty = false;
        try {
            JsonArray arr = new JsonArray();
            int idx = 0;
            for (Line l : buf) {
                JsonObject o = new JsonObject();
                o.addProperty("t", l.t());
                o.addProperty("f", l.from());
                o.addProperty("x", l.text());
                if (l.room() != null) o.addProperty("r", l.room());
                if (l.uuid() != null) o.addProperty("u", l.uuid());
                if (l.proof() != null && idx >= buf.size() - MAX_PROOF_LINES) writeProof(o, l.proof()); // 오래된 줄의 증거는 파일에 남기지 않는다
                idx++;
                arr.add(o);
            }
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, arr.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            dirty = true; // 다음 기회에 다시 쓴다
        }
    }
}
