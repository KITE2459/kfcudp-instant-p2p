package kfc.udp.core.moderation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kfc.udp.core.util.JsonFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** 입장 허용 데이터 — 허용한 사람 목록(파일)·대기자 명단·대기 중 자리 이탈 판정. 게임 모드·텔레포트·안내는 클라이언트의 {@code AdmitGate}. */
public final class AdmitList {

    private AdmitList() {}

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p");

    private static final Path FILE = Path.of("config", "instant-p2p", "admitted.json");
    public static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");

    /** 입장을 기다리는 사람 — 들어온 자리(새로 온 사람이면 월드 스폰)와 보는 방향을 기억해 두었다가 허용하면 그대로 돌려준다. */
    public record Pending(String name, double x, double y, double z, float yaw, float pitch, long at) {}

    /** 대기 시간 상한 — 방장이 자리를 비워도 대기자가 방 정원을 영원히 차지하지 못하게 한다(내보낼 뿐이라 다시 들어오면 된다). */
    public static final long PENDING_TTL_MS = 10 * 60_000L;

    public static final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    /** 허용한 사람 — uuid(소문자) → 이름. 파일에 남는다. */
    public static final Map<String, String> trusted = new LinkedHashMap<>();


    /** 마지막으로 읽거나 쓴 admitted.json 의 수정 시각(없으면 -1) — 접속 때마다 비교해, 파일을 지우거나 고치면 게임을 다시 켜지 않아도 반영한다. */
    private static long loadedStamp = Long.MIN_VALUE;

    public static long stamp() {
        try {
            return Files.getLastModifiedTime(FILE).toMillis();
        } catch (IOException e) {
            return -1;
        }
    }

    public static synchronized void load() {
        trusted.clear();
        loadedStamp = stamp();
        JsonArray arr = JsonFiles.readArray(FILE);
        if (arr == null) return;
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                String uuid = o.get("uuid").getAsString().toLowerCase(Locale.ROOT);
                UUID.fromString(uuid);
                trusted.put(uuid, o.has("name") ? o.get("name").getAsString() : "?");
            } catch (Exception ex) {
                LOG.warn("[instant-p2p] skipped a bad admitted.json entry");
            }
        }
    }

    public static synchronized void save() {
        JsonArray arr = new JsonArray();
        trusted.forEach((u, n) -> {
            JsonObject o = new JsonObject();
            o.addProperty("uuid", u);
            o.addProperty("name", n);
            arr.add(o);
        });
        JsonFiles.writeAtomic(FILE, arr);
        loadedStamp = stamp();
    }

    public static synchronized boolean isTrusted(UUID id) {
        if (stamp() != loadedStamp) load(); // 파일이 바뀌었으면(지웠으면) 다시 읽는다
        return trusted.containsKey(id.toString().toLowerCase(Locale.ROOT));
    }

    public static boolean isPending(UUID id) {
        return pending.containsKey(id);
    }

    public static List<String> pendingNames() {
        List<String> out = new ArrayList<>();
        pending.values().forEach(p -> out.add(p.name()));
        return out;
    }

    /** 두 각도의 차(도, 0~180). */
    public static float angleDiff(float a, float b) {
        return Math.abs(((a - b + 540f) % 360f) - 180f);
    }

    public static boolean drifted(double x, double y, double z, float yaw, float pitch, Pending p) {
        double dx = x - p.x(), dy = y - p.y(), dz = z - p.z();
        return dx * dx + dy * dy + dz * dz > 0.0004 || angleDiff(yaw, p.yaw()) > 0.5f || Math.abs(pitch - p.pitch()) > 0.5f;
    }


    public static UUID findPending(String name) {
        for (Map.Entry<UUID, Pending> e : pending.entrySet()) {
            if (e.getValue().name().equalsIgnoreCase(name)) return e.getKey();
        }
        return null;
    }


    /** 허용 목록에서 뺀다(다음에 들어오면 다시 묻는다). 없으면 0. */
    public static int untrust(String name) {
        String hit = null;
        synchronized (AdmitList.class) {
            for (Map.Entry<String, String> e : trusted.entrySet()) {
                if (e.getValue().equalsIgnoreCase(name)) { hit = e.getKey(); break; }
            }
            if (hit != null) trusted.remove(hit);
        }
        if (hit == null) return 0;
        save();
        return 1;
    }

    public static synchronized List<String> trustedNames() {
        return new ArrayList<>(trusted.values());
    }

}
