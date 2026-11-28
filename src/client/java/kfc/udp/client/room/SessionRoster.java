package kfc.udp.client.room;

import kfc.udp.client.chatguard.ChatContext;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.client.moderation.ReportClient;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 최근에 같이 플레이한 사람 명단 — 나간 사람도 차단 화면에서 신고·차단할 수 있게 남겨 둔다. <b>방을 나온 뒤에도</b> 신고할 수 있어야 하기 때문이다
 * (괴롭힘을 당하고 쫓겨나면 그 방을 다시 찾을 수 없다). 사람마다 마지막으로 본 시각과 그때의 방 코드를 함께 적는다.
 * <p>
 * <b>이 PC 의 {@code config/instant-p2p/recent_players.json} 에만 7일간(최대 200명) 둔다</b> — 신고할 때가 아니면 어디로도 보내지 않는다.
 * 차단 화면의 "온라인 유저 갱신"은 나간 사람을 파일에서도 지운다(그 사람들의 채팅 기록도 같이: {@link ChatContext#removeFrom}).
 * 화면이 닫혀 있는 동안에도 쌓여야 하므로 화면이 아니라 여기서 1초마다 본다.
 */
public final class SessionRoster {

    /** 마지막으로 본 시각(epoch ms)과 그때의 방 코드 — 신고가 어느 방·언제 일인지 알려 주는 데 쓴다. */
    public record Recent(String uuid, String name, long lastSeen, String room) {}

    /** 1초마다 본다 — 탭 목록을 매 틱 읽을 이유가 없다. */
    private static final int INTERVAL_TICKS = 20;
    private static final int MAX_ENTRIES = 200;
    private static final long KEEP_MS = 7L * 24 * 3600 * 1000;
    private static final long SAVE_EVERY_MS = 30_000;
    private static final Path FILE = Path.of("config", "instant-p2p", "recent_players.json");

    private static final Map<String, Recent> seen = new LinkedHashMap<>(); // 오래된 순
    private static boolean loaded, dirty;
    private static long lastSave;
    private static Object session; // 접속 세션 식별용 — 참조가 바뀌면 새 접속이다
    private static int cooldown;

    private SessionRoster() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (--cooldown > 0) return;
            cooldown = INTERVAL_TICKS;
            update();
        });
        Runtime.getRuntime().addShutdownHook(new Thread(SessionRoster::saveNow, "instant-p2p-roster-save"));
    }

    /** 지금 접속 중인 사람(나 제외)을 명단에 더하거나 마지막으로 본 시각을 새로 한다. */
    public static synchronized void update() {
        load();
        long now = System.currentTimeMillis();
        Object cur = currentSession();
        if (cur != session) {
            ReportClient.flushAll(); // 기다리던 신고(뒤 1분을 모으는 중)를 지금 보낸다
            session = cur;
            saveNow();
        }
        if (cur == null) return;
        String room = ReportClient.roomCode();
        for (P2PBanManager.BannedEntry e : online()) {
            if (e.name() == null || e.name().length() > 16) continue; // 마인크래프트 닉네임은 16자 이하 — 이상한 탭 목록으로 명단을 채우지 못하게
            Recent old = seen.remove(e.uuid()); // 다시 넣어 최근 순서로
            seen.put(e.uuid(), new Recent(e.uuid(), e.name(), now, room != null ? room : (old != null ? old.room() : null)));
            dirty = true;
        }
        long cut = now - KEEP_MS;
        seen.values().removeIf(r -> r.lastSeen() < cut);
        while (seen.size() > MAX_ENTRIES) {
            seen.remove(seen.keySet().iterator().next());
            dirty = true;
        }
        if (dirty && now - lastSave > SAVE_EVERY_MS) saveNow();
    }

    /** 명단 중 {@code exclude} 에 없는 사람(지금 접속 중이거나 이미 목록에 있는 사람을 뺀다), 이름순. */
    public static synchronized List<P2PBanManager.BannedEntry> offline(Set<String> exclude) {
        load();
        List<P2PBanManager.BannedEntry> out = new ArrayList<>();
        for (Recent r : seen.values()) {
            if (!exclude.contains(r.uuid())) out.add(new P2PBanManager.BannedEntry(r.uuid(), r.name()));
        }
        out.sort(Comparator.comparing(P2PBanManager.BannedEntry::name, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    public static synchronized Recent get(String uuid) {
        load();
        return seen.get(uuid);
    }

    public static boolean isOnline(String uuid) {
        for (P2PBanManager.BannedEntry e : online()) {
            if (e.uuid().equals(uuid)) return true;
        }
        return false;
    }

    /** "온라인 유저 갱신" — 나간 사람을 명단(파일 포함)과 그 사람들의 채팅 기록에서 지우고 지금 접속 중인 사람만 남긴다. */
    public static synchronized void clearOffline() {
        load();
        Set<String> live = online().stream().map(P2PBanManager.BannedEntry::uuid).collect(Collectors.toSet());
        Set<String> names = new java.util.HashSet<>();
        for (Recent r : seen.values()) {
            if (!live.contains(r.uuid())) names.add(r.name().toLowerCase(java.util.Locale.ROOT));
        }
        seen.keySet().retainAll(live);
        ChatContext.removeFrom(names);
        dirty = true;
        saveNow();
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(FILE)) return;
            JsonArray arr = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonArray();
            List<Recent> list = new ArrayList<>();
            long cut = System.currentTimeMillis() - KEEP_MS;
            for (var el : arr) {
                JsonObject o = el.getAsJsonObject();
                long t = o.get("t").getAsLong();
                if (t >= cut) list.add(new Recent(o.get("u").getAsString(), o.get("n").getAsString(), t,
                        o.has("r") && !o.get("r").isJsonNull() ? o.get("r").getAsString() : null));
            }
            list.sort(Comparator.comparingLong(Recent::lastSeen));
            for (Recent r : list) seen.put(r.uuid(), r);
        } catch (Exception e) {
            // 깨진 파일은 무시하고 새로 쌓는다
        }
    }

    private static synchronized void saveNow() {
        if (!loaded || !dirty) return;
        dirty = false;
        lastSave = System.currentTimeMillis();
        try {
            JsonArray arr = new JsonArray();
            for (Recent r : seen.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("u", r.uuid());
                o.addProperty("n", r.name());
                o.addProperty("t", r.lastSeen());
                if (r.room() != null) o.addProperty("r", r.room());
                arr.add(o);
            }
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, arr.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            // 저장 실패는 조용히 — 다음 기회에 다시 쓴다
            dirty = true;
        }
    }

    //? if >=26.1 {
    /*private static Object currentSession() {
        return net.minecraft.client.Minecraft.getInstance().getConnection();
    }

    // 같은 월드의 다른 플레이어(나 제외), 이름순. 방장이면 자기 서버, 접속자면 방장 서버의 탭 목록 그대로.
    public static List<P2PBanManager.BannedEntry> online() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.getConnection() == null || mc.player == null) return List.of();
        java.util.UUID me = mc.player.getUUID();
        return mc.getConnection().getOnlinePlayers().stream()
                .map(info -> info.getProfile())
                .filter(p -> !P2PBanManager.profileId(p).equals(me))
                .map(p -> new P2PBanManager.BannedEntry(P2PBanManager.profileId(p).toString(), P2PBanManager.profileName(p)))
                .sorted(Comparator.comparing(P2PBanManager.BannedEntry::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
    *///?} else {
    private static Object currentSession() {
        return net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler();
    }

    // 같은 월드의 다른 플레이어(나 제외), 이름순. 방장이면 자기 서버, 접속자면 방장 서버의 탭 목록 그대로.
    public static List<P2PBanManager.BannedEntry> online() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null || mc.player == null) return List.of();
        java.util.UUID me = mc.player.getUuid();
        return mc.getNetworkHandler().getPlayerList().stream()
                .map(entry -> entry.getProfile())
                .filter(p -> !P2PBanManager.profileId(p).equals(me))
                .map(p -> new P2PBanManager.BannedEntry(P2PBanManager.profileId(p).toString(), P2PBanManager.profileName(p)))
                .sorted(Comparator.comparing(P2PBanManager.BannedEntry::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
    //?}
}
