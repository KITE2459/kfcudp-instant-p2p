package kfc.udp.core.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import kfc.udp.core.auth.KeyFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 서버 어댑터의 IP 밴 목록({@code banned-ips.json}). 계정(UUID·이름)만 적는다 — IP 는 받지도 저장하지도 않고, 그 계정이 접속했던 IP 는
 * 시그널링 서버가 해시로 기억해 막는다(acl 의 ipBanned). 예전에 IP 의 HMAC 으로 걸어 둔 항목은 계속 적용하고 해제만 된다.
 */
final class IpBanList {

    /** {@code uuid} 가 있으면 지금 방식(계정만 적고 IP 는 서버가 안다), 없으면 예전 방식(IP 의 HMAC). */
    record Entry(String mac, String tag, String name, long at, String uuid) {
        private String id() { return uuid != null ? uuid : mac; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final byte[] key;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    IpBanList(Path configDir, String serverId) throws IOException {
        this.file = configDir.resolve("banned-ips.json");
        this.key = KeyFile.of(configDir, serverId, ".ipban", ".ipban.key").readOrCreate();
        load();
    }

    /** 예전에 IP 로 걸어 둔 밴. */
    synchronized boolean isBanned(String ip) {
        return entries.containsKey(mac(ip));
    }

    /** 계정을 IP 밴한다. 이미 밴이면 false. */
    synchronized boolean ban(String uuid, String name) throws IOException {
        if (entries.containsKey(uuid)) return false;
        entries.put(uuid, new Entry(null, null, name, System.currentTimeMillis(), uuid));
        save();
        return true;
    }

    /** 이름(지금 방식) 또는 태그(예전 방식)로 푼다. */
    synchronized boolean unban(String nameOrTag) throws IOException {
        boolean removed = entries.values().removeIf(e -> nameOrTag.equalsIgnoreCase(e.uuid() != null ? e.name() : e.tag()));
        if (removed) save();
        return removed;
    }

    synchronized List<Entry> list() {
        return new ArrayList<>(entries.values());
    }

    /** 서버에 보낼 UUID(32자리). */
    synchronized List<String> uuids() {
        return entries.values().stream().filter(e -> e.uuid() != null).map(e -> e.uuid().replace("-", "")).toList();
    }

    private String mac(String ip) {
        try {
            Mac h = Mac.getInstance("HmacSHA256");
            h.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(h.doFinal(ip.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e); // HmacSHA256 은 모든 JVM 에 필수로 들어 있다
        }
    }

    private void load() {
        try {
            if (!Files.exists(file)) return;
            List<Entry> read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), new TypeToken<List<Entry>>() {}.getType());
            if (read != null) for (Entry e : read) if (e != null && e.id() != null) entries.put(e.id(), e);
        } catch (Exception ignored) { // 깨진 파일 — 빈 목록으로 시작한다(다음 저장 때 덮어쓴다)
        }
    }

    private void save() throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, GSON.toJson(new ArrayList<>(entries.values())), StandardCharsets.UTF_8);
    }
}
