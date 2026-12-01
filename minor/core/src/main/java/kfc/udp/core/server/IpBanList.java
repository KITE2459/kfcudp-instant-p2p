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
 * 서버 어댑터의 IP 밴 목록 — 클라이언트 모드와 같은 수준으로 접속자 실제 IP 를 다룬다: 메모리에서만 쓰고(화면·채팅·로그에 찍지 않는다), 디스크에는
 * <b>평문 IP 대신 HMAC-SHA256</b> 만 남긴다(키는 설정 폴더 밖 {@link KeyFile}). IPv4 는 경우의 수가 작아 그냥 해시는 금방 풀리지만 키가 있는 HMAC 는
 * 키 없이는 풀 수 없다. 사람은 짧은 태그(HMAC 앞 8글자)로 관리한다. 키가 사라지면 밴 목록은 쓸 수 없게 된다(다시 밴하면 된다).
 */
final class IpBanList {

    record Entry(String mac, String tag, String name, long at) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final byte[] key;
    private final Map<String, Entry> byMac = new LinkedHashMap<>();

    IpBanList(Path configDir, String serverId) throws IOException {
        this.file = configDir.resolve("banned-ips.json");
        this.key = KeyFile.of(configDir, serverId, ".ipban", ".ipban.key").readOrCreate();
        load();
    }

    synchronized boolean isBanned(String ip) {
        return byMac.containsKey(mac(ip));
    }

    /** IP 를 밴하고 태그를 돌려준다. 이미 밴이면 기존 태그. */
    synchronized String ban(String ip, String name) throws IOException {
        String m = mac(ip);
        Entry old = byMac.get(m);
        if (old != null) return old.tag();
        Entry e = new Entry(m, m.substring(0, 8), name, System.currentTimeMillis());
        byMac.put(m, e);
        save();
        return e.tag();
    }

    synchronized boolean unban(String tag) throws IOException {
        boolean removed = byMac.values().removeIf(e -> e.tag().equalsIgnoreCase(tag));
        if (removed) save();
        return removed;
    }

    synchronized List<Entry> list() {
        return new ArrayList<>(byMac.values());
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
            if (read != null) for (Entry e : read) if (e != null && e.mac() != null && e.mac().length() >= 8) byMac.put(e.mac(), e);
        } catch (Exception ignored) { // 깨진 파일 — 빈 목록으로 시작한다(다음 저장 때 덮어쓴다)
        }
    }

    private void save() throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, GSON.toJson(new ArrayList<>(byMac.values())), StandardCharsets.UTF_8);
    }
}
