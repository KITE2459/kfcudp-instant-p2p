package kfc.udp.core.moderation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kfc.udp.core.util.JsonFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** 화이트리스트 데이터(명단 파일·켜짐 상태). 명령어·자동완성은 클라이언트의 {@code P2PWhitelistManager}. */
public final class WhiteList {

    private WhiteList() {}

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-whitelist");

    private static final Path CONFIG_DIR      = Path.of("config", "instant-p2p");
    private static final Path WHITELIST_FILE  = CONFIG_DIR.resolve("whitelist.json");

    /** uuid → {uuid,name} */
    public static final Map<String, JsonObject> whitelist = new LinkedHashMap<>();
    /** 명단은 저장되지만 on/off는 방 열 때마다 꺼진 상태로 시작한다 — 세션 간 지속 안 함. */
    private static volatile boolean enabled = false;

    // -------------------------------------------------------------------------
    // 데이터 로드 / 저장
    // -------------------------------------------------------------------------

    public static void load() {
        whitelist.clear();
        enabled = false;
        JsonArray arr = JsonFiles.readArray(WHITELIST_FILE);
        if (arr == null) return;
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (o.has("uuid")) whitelist.put(o.get("uuid").getAsString(), o);
            } catch (Exception ex) {
                LOG.warn("[instant-p2p] skipped a bad whitelist entry");
            }
        }
    }

    private static void saveWhitelist() {
        JsonArray arr = new JsonArray();
        whitelist.values().forEach(arr::add);
        JsonFiles.writeAtomic(WHITELIST_FILE, arr);
    }

    // -------------------------------------------------------------------------
    // 화이트리스트 조작
    // -------------------------------------------------------------------------

    public static void addPlayer(String uuid, String name) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        whitelist.put(uuid, o);
        saveWhitelist();
        kfc.udp.core.HostBridge.aclChanged();
    }

    public static boolean removePlayer(String name) {
        boolean removed = whitelist.entrySet().removeIf(e ->
                e.getValue().get("name").getAsString().equalsIgnoreCase(name));
        if (removed) {
            saveWhitelist();
            kfc.udp.core.HostBridge.aclChanged();
        }
        return removed;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
        kfc.udp.core.HostBridge.aclChanged();
    }

    /** 서버에 알릴 허용 목록(UUID) — 화이트리스트가 꺼져 있으면 null(서버가 허용 목록을 쓰지 않는다). */
    public static java.util.List<String> allowListOrNull() {
        return enabled ? new java.util.ArrayList<>(whitelist.keySet()) : null;
    }

    /** 화이트리스트가 켜져 있고 이 사람이 그 안에 있는가(꺼져 있으면 false) — 관전 대기(AdmitGate)에서 "믿는 사람"을 가릴 때 쓴다. */
    public static boolean isWhitelisted(String uuid) {
        return enabled && whitelist.containsKey(uuid);
    }

    /** {@link P2PBanManager#checkCanJoin}에서 호출 — 화이트리스트가 꺼져 있으면 항상 통과. */
    public static boolean canJoin(String uuid) {
        return !enabled || whitelist.containsKey(uuid);
    }

}
