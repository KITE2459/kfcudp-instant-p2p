package kfc.udp.client.moderation;

import kfc.udp.client.util.JsonFiles;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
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

/**
 * OP 목록을 월드가 아니라 <b>파일</b>로 관리한다 — {@code config/instant-p2p/ops.json}(바닐라 {@code ops.json} 과 같은 이름·같은 형식:
 * {@code {"uuid","name","level","bypassesPlayerLimit"}} 배열). 어느 월드에서든 이 모드로 방을 열면 이 목록의 사람들이 OP 가 되고(방을 열 때 바닐라 OP 목록에 올린다),
 * {@code /op}·{@code /deop} 은 이 파일을 고친다. 방을 닫으면 <b>이 파일에 있는 사람</b>을 바닐라 OP 목록에서 내린다 — 파일에 없는 월드의 OP 는 건드리지 않고,
 * 이 모드로 연 방이 아닌 평범한 LAN·싱글플레이에는 아무 영향이 없다. (바닐라는 OP 를 줄 때마다 게임 폴더의 ops.json 에도 저장하므로, 닫을 때 내리지 않으면 방이 닫힌 뒤에도 OP 가 남는다.)
 * <p>
 * 파일은 방을 열 때마다 다시 읽는다(손으로 고쳐 두면 다음 방부터 적용). 형식이 바닐라와 같아서 {@code ops.json} 을 그대로 복사해 와도 된다.
 */
public final class P2POpManager {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p");
    private static final Path OPS_FILE = Path.of("config", "instant-p2p", "ops.json");

    /** uuid(하이픈 있는 소문자) → 바닐라 형식 항목. */
    private static final Map<String, JsonObject> ops = new LinkedHashMap<>();
    /** 이번 방에서 우리가 바닐라 OP 목록에 올린 UUID — 방을 닫을 때 이 사람들만 내린다. */
    private static final Set<String> grantedHere = new LinkedHashSet<>();

    private P2POpManager() {}

    private static String key(String uuid) {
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

    /** 방을 열 때(서버 스레드) — 파일의 사람들을 바닐라 OP 목록에 올린다(이미 OP 면 그대로 둔다). */
    public static void applyToServer(MinecraftServer server) {
        load(); // 손으로 고친 파일이 이번 방부터 적용되게
        List<JsonObject> entries;
        synchronized (P2POpManager.class) {
            entries = new ArrayList<>(ops.values());
        }
        for (JsonObject o : entries) {
            try {
                String uuid = o.get("uuid").getAsString();
                String name = o.get("name").getAsString();
                P2PBanManager.ProfileLookup lookup = new P2PBanManager.ProfileLookup(UUID.fromString(uuid), name);
                int level = o.has("level") ? Math.max(1, Math.min(4, o.get("level").getAsInt())) : 2; // 손으로 고친 값이 범위를 벗어나도 바닐라가 받는 1~4 로
                // 파일의 레벨로 올린다 — 이미 월드 OP 목록에 낮은 레벨로 남아 있어도(예전 방의 흔적) 파일 기준으로 덮어쓴다
                P2PBanManager.grantOpPublic(server, lookup, level);
                noteGranted(uuid);
            } catch (Exception ex) {
                LOG.warn("[instant-p2p] could not apply an ops.json entry: {}", ex.getMessage());
            }
        }
    }

    /** 방을 닫을 때(서버 스레드) — 이번 방에서 우리가 올린 사람만 바닐라 OP 목록에서 내린다. */
    public static void revokeFromServer(MinecraftServer server) {
        // 파일에 있는 사람은 전부 내린다(이번 방에서 올린 사람 + 예전 방에서 바닐라가 ops.json 에 남겨 둔 사람) — 파일이 OP 의 유일한 기준이라
        // 방이 닫힌 뒤의 월드(싱글플레이·일반 LAN)에는 이 파일의 OP 가 남아 있지 않게 한다.
        List<String> granted;
        synchronized (P2POpManager.class) {
            Set<String> all = new LinkedHashSet<>(grantedHere);
            all.addAll(ops.keySet());
            granted = new ArrayList<>(all);
            grantedHere.clear();
        }
        for (String uuid : granted) {
            try {
                String name = "?";
                synchronized (P2POpManager.class) {
                    JsonObject o = ops.get(uuid);
                    if (o != null) name = o.get("name").getAsString();
                }
                P2PBanManager.revokeOpPublic(server, new P2PBanManager.ProfileLookup(UUID.fromString(uuid), name));
            } catch (Exception ex) {
                LOG.warn("[instant-p2p] could not revoke op: {}", ex.getMessage());
            }
        }
    }
}
