package kfc.udp.core.room;

import kfc.udp.core.config.P2PConfig;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 개발자·서포터·방송인 UUID 목록 — mc-signaling의 {@code GET /api/v1/roles}에서 받아온다.
 * 예전엔 DevBadge 클래스에 UUID가 하드코딩돼 있어서 한 명 추가하려면 모드를 다시 빌드·배포해야
 * 했다 — 이제 서버의 roles.json만 고치면(재시작도 필요 없다, mc-signaling이
 * 요청마다 파일을 새로 읽는다) 다음 새로고침 때 바로 반영된다.
 * <p>
 * DevNameMixin/DevBadgeMixin이 이름 하나 그릴 때마다 {@link #isDev}/{@link #isSupporter}를
 * 부르지만(매 프레임 가능) 이건 그냥 메모리 Set.contains라 네트워크와 무관 — 실제 새로고침은
 * 주기적 타이머가 아니라 명시적 호출로만 일어난다 — 방을 열거나 들어갈 때
 * ({@code QuicBridge.startHost}/{@code start})의 {@link #refreshAsync()}, 그리고 방장이 접속
 * 로그인을 시작할 때의 {@link #refreshForLogin}({@code RoomRoles.refreshForLogin})뿐이다.
 * 방을 안 켜고 있는 동안은 네트워크를 아예 안 탄다.
 * <p>
 * 로컬 파일 캐시는 일부러 안 둔다 — 새로고침이 실패해도(성공했을 때만 덮어쓰므로) 그 세션
 * 안에서는 마지막 성공값이 메모리에 그대로 남아 있어서, 파일로 남기는 이득은 "이번 실행에서
 * 첫 새로고침이 하필 실패하는" 딱 그 경우뿐이다(다음 방을 열면 곧 복구된다) — 그 정도를 아끼자고
 * 로컬에 사람이 편집 가능한 파일을 남기고 싶지 않다는 게 이 설계의 요지.
 */
public final class Roles {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-roles");
    private static final Gson GSON = new GsonBuilder().create();
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(5);

    /**
     * mc-signaling의 개인키(-roles-sign-key)로 서명한 응답만 믿는다 — SIGNALING_URL 기본값이
     * ws://(평문)라 이 REST 호출도 평문 http라서, 같은 네트워크의 중간자가 응답을 가로채 자기
     * UUID를 dev/streamer로 끼워 넣을 수 있다. 대칭키(HMAC)로는 못 막는다 — 클라이언트에 박아 넣는
     * 값은 jar를 풀면 누구나 꺼낼 수 있어 "비밀"이 아니기 때문. 그래서 개인키는 서버에만 두고
     * 공개키만 여기 박아, 서명 없는(혹은 검증 실패한) 응답은 통째로 버린다(이전 캐시 값 유지).
     * 서버가 아직 서명 안 하면(개인키 미설정) 이 검증에 걸려 새 값이 전혀 반영되지 않으니 —
     * roles.json을 실제로 쓰려면 서버에도 -roles-sign-key를 설정해야 한다.
     */
    private static final String PUBLIC_KEY_B64 = "bBrZee5a/YT/UyoXRY5DiHAhvRGfaeKtOekGVBhMEeo=";
    private static final byte[] ED25519_SPKI_PREFIX =
            {0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00};
    private static final PublicKey SIGNING_KEY = loadPublicKey();

    private static volatile Set<UUID> dev = Set.of();
    private static volatile Set<UUID> supporter = Set.of();
    private static volatile Set<UUID> streamer = Set.of();
    /** 치지직 연동 방송인의 채널 이름(서버 서명 응답) — 방의 스트리머 채널 태그와 대조하는 근거. */
    private static volatile java.util.Map<UUID, String> streamerNames = java.util.Map.of();
    private static volatile boolean loaded = false;

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(HTTP_TIMEOUT)
            .build();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "instant-p2p-roles");
        t.setDaemon(true);
        return t;
    });

    private Roles() {}

    /** 테스트 전용 — 서명 검증을 거치는 진짜 경로(apply)를 거치지 않고 dev 목록을 직접 둔다. */
    static void testSetDev(Set<UUID> ids) {
        dev = ids;
    }

    public static boolean isDev(UUID id) {
        return id != null && dev.contains(id);
    }

    public static boolean isSupporter(UUID id) {
        return id != null && supporter.contains(id);
    }

    public static boolean isStreamer(UUID id) {
        return id != null && streamer.contains(id);
    }

    /** 이 방송인의 치지직 채널 이름, 모르면(수동 등록 방송인 포함) null. */
    /** 서명이 맞는 응답을 한 번이라도 받았는지 — 받기 전에는 "내 채널" 표시를 비워 둔다(잘못된 "조건 부족"을 잠깐 보이지 않게). */
    public static boolean isLoaded() {
        return loaded;
    }

    /** 채널 이름의 해시(방송인 UUID → 값). 서버는 남의 이름을 주지 않고 이것만 준다. */
    private static volatile java.util.Map<UUID, String> streamerNameKeys = java.util.Map.of();

    /** 서버 streamerNameHash 와 같아야 한다. */
    static String nameKey(String channelName) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(
                    ("ip2p-streamer:" + P2PConfig.streamerKey(P2PConfig.cleanStreamerChannel(channelName)))
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 쉼표로 이어 둔 스트리머 채널 목록에 이 방송인의 채널 이름이 있는지. */
    public static boolean isNamedIn(UUID id, String csv) {
        String key = id == null || csv == null ? null : streamerNameKeys.get(id);
        if (key == null) return false;
        for (String part : csv.split(",")) if (key.equals(nameKey(part))) return true;
        return false;
    }

    /** 내 채널 이름 — 서버는 본인 것만 준다(남의 UUID 는 null). */
    public static String streamerName(UUID id) {
        return id == null ? null : streamerNames.get(id);
    }

    /** 이 치지직 채널 이름이 서버가 서명한 방송인 목록에 있는지 — 방 목록에서 방장이 적은 허용 스트리머 이름이
     * 실제 연동된 채널인지(인증) 이름만 적은 것인지(미인증) 보여 줄 때 쓴다. 목록을 받기 전이면 false. */
    public static boolean isLinkedStreamerChannel(String channelName) {
        return streamerNameKeys.containsValue(nameKey(channelName));
    }

    /** instant-p2p 방을 열거나(QuicBridge.startHost) 들어갈 때(QuicBridge.start), 그리고 방 목록 화면을 열 때
     * (RoomListScreen — 방송 표시 툴팁이 허용 스트리머의 인증 여부를 이 목록과 대조한다)만 부른다 —
     * 그 외엔 쓸 데가 없으니 네트워크를 탈 이유가 없다. 백그라운드 스레드에서 돌고 즉시
     * 리턴하므로 호출부를 막지 않는다. */
    public static void refreshAsync() {
        EXECUTOR.execute(Roles::refreshNow);
    }

    /** 새로고침이 끝난 뒤(실패해도) after 를 이 백그라운드 스레드에서 실행한다 — 받아 온 목록을 보고 뭔가 해야 할 때. */
    public static void refreshThen(Runnable after) {
        EXECUTOR.execute(() -> {
            refreshNow();
            after.run();
        });
    }

    /**
     * 지금 새로고침하고, 그 결과를 기다릴 수 있는 future 를 돌려준다(<b>부르는 스레드는 막지 않는다</b>) — 방장이 접속자의 로그인을
     * 이것이 끝날 때까지만 미룬다. 접속 판정의 정원 무시 입장과 탭 목록 배지가 그 순간의 목록으로 굳기 때문이다.
     * timeoutMs 가 지나면 끝난 것으로 쳐서 캐시값으로 진행하고, 뒤늦게 도착한 결과는 onChanged 로 반영된다.
     */
    public static java.util.concurrent.CompletableFuture<?> refreshForLogin(long timeoutMs, Runnable onChanged) {
        java.util.concurrent.CompletableFuture<Boolean> f =
                java.util.concurrent.CompletableFuture.supplyAsync(Roles::refreshNow, EXECUTOR);
        f.thenAccept(changed -> {
            if (changed) onChanged.run();
        });
        return f.copy().completeOnTimeout(false, timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /** 토큰을 실어야 내 채널 이름이 온다. 정품 확인이 안 되면 토큰 없이 받는다. */
    private static String rolesUrl() {
        kfc.udp.core.signaling.MojangAuth.ensureToken();
        return kfc.udp.core.signaling.MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/roles");
    }

    /** @return 목록이 실제로 바뀌었으면 true(실패·무변화는 false). */
    private static boolean refreshNow() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(rolesUrl()))
                    .timeout(HTTP_TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<String> resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                LOG.warn("[roles] fetch failed: HTTP {}", resp.statusCode());
                return false;
            }
            String sigB64 = resp.headers().firstValue("X-Roles-Signature").orElse(null);
            if (!verifySignature(resp.body(), sigB64)) {
                LOG.warn("[roles] response signature missing or invalid, ignoring (possible tampering)");
                return false;
            }
            return apply(resp.body());
        } catch (Exception e) {
            LOG.warn("[roles] fetch failed: {}", e.getMessage());
            return false;
        }
    }

    /** @return 세 목록 중 하나라도 실제로 달라졌으면 true. */
    private static boolean apply(String json) {
        JsonObject o;
        try {
            o = GSON.fromJson(json, JsonObject.class);
        } catch (Exception e) {
            LOG.warn("[roles] malformed response, keeping previous values: {}", e.getMessage());
            return false;
        }
        if (o == null) return false;
        Set<UUID> newDev = parseUuids(o, "dev");
        Set<UUID> newSupporter = parseUuids(o, "supporter");
        Set<UUID> newStreamer = parseUuids(o, "streamer");
        java.util.Map<UUID, String> newNames = parseNames(o);
        java.util.Map<UUID, String> newKeys = new java.util.HashMap<>();
        if (o.has("streamerNameKeys") && o.get("streamerNameKeys").isJsonObject()) {
            for (var e : o.getAsJsonObject("streamerNameKeys").entrySet()) {
                try {
                    newKeys.put(UUID.fromString(e.getKey()), e.getValue().getAsString());
                } catch (Exception ignored) {
                    // 잘못된 한 줄 때문에 나머지를 버리지 않는다.
                }
            }
        }
        boolean changed = !newKeys.equals(streamerNameKeys) || !newDev.equals(dev) || !newSupporter.equals(supporter) || !newStreamer.equals(streamer)
                || !newNames.equals(streamerNames);
        dev = newDev;
        supporter = newSupporter;
        streamer = newStreamer;
        streamerNames = newNames;
        streamerNameKeys = java.util.Map.copyOf(newKeys);
        loaded = true;
        if (changed) {
            LOG.debug("[roles] updated: dev={} supporter={} streamer={}", dev.size(), supporter.size(), streamer.size());
        }
        return changed;
    }

    private static PublicKey loadPublicKey() {
        try {
            byte[] raw = Base64.getDecoder().decode(PUBLIC_KEY_B64);
            byte[] spki = new byte[ED25519_SPKI_PREFIX.length + raw.length];
            System.arraycopy(ED25519_SPKI_PREFIX, 0, spki, 0, ED25519_SPKI_PREFIX.length);
            System.arraycopy(raw, 0, spki, ED25519_SPKI_PREFIX.length, raw.length);
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(spki));
        } catch (Exception e) {
            LOG.error("[roles] failed to load embedded signing public key: {}", e.getMessage());
            return null;
        }
    }

    private static boolean verifySignature(String body, String sigB64) {
        // Ed25519 서명은 64바이트 = base64 88자 — 길이가 다르면 디코딩하지 않는다(헤더는 밖에서 온 값, CVE-2026-114938 Base64 디코더 취약 경로를 입력 크기로 막는다).
        if (sigB64 == null || sigB64.length() != 88 || SIGNING_KEY == null) return false;
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(SIGNING_KEY);
            verifier.update(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(sigB64));
        } catch (Exception e) {
            LOG.warn("[roles] signature verification error: {}", e.getMessage());
            return false;
        }
    }

    private static java.util.Map<UUID, String> parseNames(JsonObject o) {
        if (!o.has("streamerNames") || !o.get("streamerNames").isJsonObject()) return java.util.Map.of();
        java.util.Map<UUID, String> out = new java.util.HashMap<>();
        for (var e : o.getAsJsonObject("streamerNames").entrySet()) {
            try {
                String name = P2PConfig.cleanStreamerChannel(e.getValue().getAsString());
                if (!name.isEmpty()) out.put(UUID.fromString(e.getKey()), name);
            } catch (Exception ignored) {
                // 잘못된 한 줄 때문에 나머지를 버리지 않는다.
            }
        }
        return java.util.Map.copyOf(out);
    }

    private static Set<UUID> parseUuids(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonArray()) return Set.of();
        Set<UUID> out = new HashSet<>();
        for (var el : o.getAsJsonArray(key)) {
            try {
                out.add(UUID.fromString(el.getAsString()));
            } catch (Exception ignored) {
                // 잘못 적힌 UUID 한 줄 때문에 나머지 목록까지 버리지 않는다.
            }
        }
        return Set.copyOf(out);
    }
}
