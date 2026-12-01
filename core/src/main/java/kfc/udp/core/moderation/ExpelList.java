package kfc.udp.core.moderation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kfc.udp.core.util.JsonFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 추방 데이터 — 내가 건 추방 대상 기록(파일)과 방장 쪽 "누가 누구를 추방했나" 맵. 패킷·강퇴 처리는 클라이언트의 {@code ExpelManager}. */
public final class ExpelList {

    private ExpelList() {}

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-expel");
    private static final Path CONFIG_DIR = Path.of("config", "instant-p2p");
    private static final Path EXPELLED_TARGETS_FILE = CONFIG_DIR.resolve("expelled-players.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ISO_INSTANT;

    private static final Map<String, JsonObject> myExpelledTargets = new LinkedHashMap<>();

    /** KfcudpClient.onInitializeClient에서 register()와 함께 1회 부른다. */
    public static synchronized void load() {
        myExpelledTargets.clear();
        JsonArray arr = JsonFiles.readArray(EXPELLED_TARGETS_FILE);
        if (arr == null) return;
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (o.has("uuid")) myExpelledTargets.put(o.get("uuid").getAsString(), o);
            } catch (Exception ex) {
                LOG.warn("[expel] skipped a bad expelled-target entry");
            }
        }
    }

    public static synchronized void saveExpelledTargets() {
        JsonArray arr = new JsonArray();
        myExpelledTargets.values().forEach(arr::add);
        JsonFiles.writeAtomic(EXPELLED_TARGETS_FILE, arr);
    }

    public static synchronized void rememberExpelledTarget(UUID target, String name) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", target.toString());
        o.addProperty("name", name != null ? name : "");
        o.addProperty("created", FMT.format(Instant.now()));
        myExpelledTargets.put(target.toString(), o);
        saveExpelledTargets();
    }

    public static synchronized void forgetExpelledTarget(UUID target) {
        if (myExpelledTargets.remove(target.toString()) != null) saveExpelledTargets();
    }

    /** UUID → 마지막으로 알려진 이름(P2PBanManager.BannedEntry와 같은 모양). 재접속 때 목록을
     * 다시 흘려보내는 register()의 ALLOW_GAME 핸들러만 쓰는 내부용이다 — 예전엔 별도 추방 목록
     * 화면이 이걸 읽었지만 그 화면은 BlockedPlayersScreen으로 합쳐지며 없어졌다. */
    public record ExpelledTarget(UUID uuid, String name) {}

    public static synchronized java.util.List<ExpelledTarget> myExpelledTargets() {
        return myExpelledTargets.values().stream()
                .map(o -> new ExpelledTarget(UUID.fromString(o.get("uuid").getAsString()),
                        o.has("name") ? o.get("name").getAsString() : ""))
                .sorted(java.util.Comparator.comparing(ExpelledTarget::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** 추방 대상 UUID → 그 추방을 건 사람들(등급자) UUID 집합. 비어있으면(또는 키가 없으면) 추방
     * 상태 아님 — P2PBanManager.checkCanJoin이 재입장을 거부할 때, 그리고 onDisconnect가 나가는
     * 사람이 걸어둔 추방을 풀 때 이 맵을 본다. */
    public static final Map<UUID, Set<UUID>> holders = new ConcurrentHashMap<>();

    /** 지금 이 UUID가 추방 상태라 재입장이 막혀야 하는지 — P2PBanManager.checkCanJoin에서 부른다. */
    public static boolean isExpelled(UUID id) {
        Set<UUID> h = holders.get(id);
        return h != null && !h.isEmpty();
    }


}
