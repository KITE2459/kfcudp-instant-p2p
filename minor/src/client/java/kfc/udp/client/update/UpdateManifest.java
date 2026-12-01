package kfc.udp.client.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kfc.udp.client.signaling.ModVersionCheck;
import kfc.udp.client.util.P2PConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 자동 업데이트의 "새 버전 정보" — 릴리스 CI 가 만들고 Ed25519 로 서명해 시그널링 서버의 version.json 에 넣는다
 * (서버 /api/v1/version 의 manifest·sig, 둘 다 base64).
 * <p>
 * <b>믿을 근거는 이 jar 안의 공개키뿐이다.</b> jar 를 내려주는 서버도 믿지 않는다 — 서버가 털려도 서명 키가 없으면 가짜 jar 를
 * 깔게 할 수 없다. 서명이 맞으면 매니페스트의 sha256 을 믿고, 받은 jar 를 그 값과 대조한다(ModUpdater).
 * 내 버전보다 높지 않은 매니페스트는 버린다 — 옛 매니페스트를 다시 보내 구버전으로 되돌리는 것(다운그레이드)을 막는다.
 * <p>
 * 매니페스트(JSON, 서명 대상은 base64 를 푼 바이트 그대로):
 * <pre>{"schema":1,"version":"1.7.0","url":"/dl/instant-p2p-1.7.0.jar","sha256":"<64 hex>","size":123,
 *  "notes":[{"version":"1.7.0","date":"2026-11-30","ko":["…"],"en":["…"]}, …]}</pre>
 * url 은 보통 경로만 있다 — 지금 붙는 시그널링 서버에서 받는다({@link #resolve}, 서버 download.go).
 * notes 는 저장소의 assets/instant-p2p/changelog.json 의 versions 를 그대로 옮긴 것이다(최신이 먼저).
 */
public record UpdateManifest(String version, URI url, String sha256, long size, List<ReleaseNotes.Entry> notes) {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-update");

    /**
     * 서명 공개키(Ed25519 원시 32바이트, base64). 비밀키는 저장소에 없다 — GitHub 시크릿 UPDATE_SIGNING_KEY 가 1번이고, 2번은 예비 키로
     * 따로 보관한다(1번을 잃거나 바꿔야 할 때 2번으로 서명하면 이미 깔린 모드도 받아들인다). 키를 바꾸면 여기 두 줄을 같이 바꾼다.
     */
    private static final String[] PUBLIC_KEYS = {
            "ewxNuSFIzt1aKfc4cItO53sCP5m6Ww1Ao4c4k5VAhcc=",
            "cdSpbsWZg/w+R57j4HbdhNekU//s0W3mK8f7Am7C+Ho=",
    };
    /** Ed25519 공개키의 X.509(SubjectPublicKeyInfo) 머리 — 뒤에 원시 32바이트를 붙이면 자바가 읽는 형식이 된다. */
    private static final byte[] X509_PREFIX = HexFormat.of().parseHex("302a300506032b6570032100");

    private static final Pattern VERSION = Pattern.compile("\\d+(\\.\\d+){0,3}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    /** 통합 jar 는 지금 1MB 남짓이다 — 이보다 크다고 적힌 매니페스트는 잘못 만든 것으로 본다. */
    private static final long MAX_SIZE = 64L << 20;

    /** 서명·형식이 맞고 내 버전보다 높으면 매니페스트, 아니면 null(이유는 로그). */
    public static UpdateManifest verify(String manifestB64, String sigB64) {
        if (manifestB64 == null || sigB64 == null || manifestB64.isEmpty() || sigB64.isEmpty()) return null;
        try {
            byte[] body = Base64.getDecoder().decode(manifestB64);
            byte[] sig = Base64.getDecoder().decode(sigB64);
            if (!signedByUs(body, sig)) {
                LOG.warn("[update] 매니페스트 서명이 맞지 않는다 — 자동 업데이트를 쓰지 않는다");
                return null;
            }
            UpdateManifest m = parse(new String(body, StandardCharsets.UTF_8), URI.create(P2PConfig.SIGNALING_HTTP_URL));
            if (m == null) {
                LOG.warn("[update] 서명은 맞지만 매니페스트 형식이 틀렸다 — 자동 업데이트를 쓰지 않는다");
                return null;
            }
            if (ModVersionCheck.compare(m.version(), P2PConfig.MOD_VERSION) <= 0) return null; // 같거나 낮다 = 받을 것 없음
            return m;
        } catch (IllegalArgumentException e) {
            LOG.warn("[update] 매니페스트를 읽지 못했다: {}", e.toString());
            return null;
        }
    }

    static boolean signedByUs(byte[] body, byte[] sig) {
        for (String k : PUBLIC_KEYS) {
            try {
                byte[] raw = Base64.getDecoder().decode(k);
                byte[] der = new byte[X509_PREFIX.length + raw.length];
                System.arraycopy(X509_PREFIX, 0, der, 0, X509_PREFIX.length);
                System.arraycopy(raw, 0, der, X509_PREFIX.length, raw.length);
                PublicKey key = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(der));
                Signature s = Signature.getInstance("Ed25519");
                s.initVerify(key);
                s.update(body);
                if (s.verify(sig)) return true;
            } catch (Exception e) {
                LOG.debug("[update] 공개키 확인 실패: {}", e.toString());
            }
        }
        return false;
    }

    static UpdateManifest parse(String json, URI signalingBase) {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return null;
        }
        if (!root.isJsonObject()) return null;
        JsonObject o = root.getAsJsonObject();
        if (intOf(o, "schema") != 1) return null;
        String version = stringOf(o, "version"), url = stringOf(o, "url"), sha = stringOf(o, "sha256");
        long size = o.has("size") && o.get("size").isJsonPrimitive() ? o.get("size").getAsLong() : -1;
        // 버전은 파일 이름(instant-p2p-<버전>.jar)이 되므로 숫자와 점만 받는다.
        if (version == null || !VERSION.matcher(version).matches()) return null;
        if (sha == null || !SHA256.matcher(sha).matches() || size <= 0 || size > MAX_SIZE) return null;
        URI uri = resolve(url, signalingBase);
        if (uri == null) return null;
        List<ReleaseNotes.Entry> notes = o.has("notes") && o.get("notes").isJsonArray()
                ? ReleaseNotes.parse(o.getAsJsonArray("notes")) : List.of();
        return new UpdateManifest(version, uri, sha, size, notes);
    }

    /**
     * jar 주소. "/dl/instant-p2p-&lt;버전&gt;.jar" 처럼 경로만 있으면 지금 붙는 시그널링 서버(base)에서 받는다 — 그래서 테스트 서버에
     * 붙은 모드는 테스트 서버에서, 운영 모드는 운영 서버에서 받는다. 이때 방식(https/http)은 사용자가 정한 시그널링 주소를 따른다
     * (운영은 wss → https). 다른 호스트를 적은 절대 주소는 https 만 받고, 다른 호스트로 가는 "//호스트/…" 꼴은 받지 않는다.
     * 어느 쪽이든 받은 파일은 서명된 sha256 과 대조하므로, 주소 규칙은 엉뚱한 곳에 요청을 보내지 않기 위한 것이다.
     */
    static URI resolve(String url, URI signalingBase) {
        if (url == null) return null;
        try {
            boolean relative = url.startsWith("/") && !url.startsWith("//");
            URI u = relative ? signalingBase.resolve(url) : URI.create(url);
            if (u.getHost() == null || !(relative || "https".equals(u.getScheme()))) return null;
            return u;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String stringOf(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private static int intOf(JsonObject o, String key) {
        JsonElement e = o.get(key);
        try {
            return e != null && e.isJsonPrimitive() ? e.getAsInt() : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }
}
