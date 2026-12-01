package kfc.udp.core.moderation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kfc.udp.core.util.JsonFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** OP 목록 데이터({@code config/instant-p2p/ops.json}) — 파일 읽기·쓰기. 월드의 바닐라 OP 목록에 올리고 내리는 일은 클라이언트의 {@code P2POpManager}. */
public final class OpList {

    private OpList() {}

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p");
    private static final Path OPS_FILE = Path.of("config", "instant-p2p", "ops.json");

    /** uuid(하이픈 있는 소문자) → 바닐라 형식 항목. */
    public static final Map<String, JsonObject> ops = new LinkedHashMap<>();
    /** 이번 방에서 우리가 바닐라 OP 목록에 올린 UUID — 방을 닫을 때 이 사람들만 내린다. */
    public static final Set<String> grantedHere = new LinkedHashSet<>();


    public static String key(String uuid) {
        return uuid == null ? "" : uuid.toLowerCase(java.util.Locale.ROOT);
    }

    public static synchronized void load() {
        ops.clear();
        JsonArray arr = JsonFiles.readArray(OPS_FILE);
        if (arr == null) return;
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                String uuid = o.get("uuid").getAsString();
                UUID.fromString(uuid); // 형식 검증
                if (!o.has("name")) continue;
                ops.put(key(uuid), o);
            } catch (Exception ex) {
                LOG.warn("[instant-p2p] skipped a bad ops.json entry");
            }
        }
    }

    private static void save() {
        JsonArray arr = new JsonArray();
        ops.values().forEach(arr::add);
        JsonFiles.writeAtomic(OPS_FILE, arr);
    }

    public static synchronized boolean contains(String uuid) {
        return ops.containsKey(key(uuid));
    }

    /** 파일에 올린다(이미 있으면 그대로). 바닐라 형식 — level 2(통합 서버의 기본 OP 권한 — 치트 명령어). */
    public static synchronized void add(String uuid, String name) {
        if (ops.containsKey(key(uuid))) return;
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        o.addProperty("level", 2);
        o.addProperty("bypassesPlayerLimit", false);
        ops.put(key(uuid), o);
        save();
    }

    /** 파일에서 뺀다. @return 있었으면 true */
    public static synchronized boolean remove(String uuid) {
        boolean removed = ops.remove(key(uuid)) != null;
        if (removed) save();
        grantedHere.remove(key(uuid));
        return removed;
    }

    public static synchronized List<String> names() {
        List<String> out = new ArrayList<>();
        for (JsonObject o : ops.values()) out.add(o.get("name").getAsString());
        return out;
    }

    /** 이번 방에서 바닐라 OP 목록에 올렸다고 기록 — 방을 닫을 때 내린다. */
    public static synchronized void noteGranted(String uuid) {
        grantedHere.add(key(uuid));
    }

}
