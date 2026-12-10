package kfc.udp.core.update;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** 자동 업데이트가 믿는 것 — 서명·형식·주소 규칙. 여기가 뚫리면 가짜 jar 가 설치되므로 거절 사례를 촘촘히 둔다. */
class UpdateManifestTest {

    private static final URI BASE = URI.create("https://signal.example");
    private static final String SHA = "a".repeat(64);

    private static String manifest(String version, String url, String sha, long size, int schema) {
        return "{\"schema\":" + schema + ",\"version\":\"" + version + "\",\"url\":\"" + url + "\",\"sha256\":\"" + sha + "\",\"size\":" + size + "}";
    }

    @Test
    void 올바른_매니페스트() {
        UpdateManifest m = UpdateManifest.parse(manifest("1.7.5", "/dl/instant-p2p-1.7.5.jar", SHA, 9_000_000, 1), BASE);
        assertNotNull(m);
        assertEquals("1.7.5", m.version());
        assertEquals(URI.create("https://signal.example/dl/instant-p2p-1.7.5.jar"), m.url());
        assertEquals(9_000_000, m.size());
    }

    @Test
    void 네_자리_버전도_받는다() {
        assertNotNull(UpdateManifest.parse(manifest("1.7.4.1", "/dl/x.jar", SHA, 100, 1), BASE));
    }

    @Test
    void 형식이_틀리면_거절() {
        assertNull(UpdateManifest.parse(manifest("1.7.5", "/dl/x.jar", SHA, 100, 2), BASE), "schema 가 1 이 아니다");
        assertNull(UpdateManifest.parse(manifest("1.7.5/../x", "/dl/x.jar", SHA, 100, 1), BASE), "버전에 경로가 섞였다");
        assertNull(UpdateManifest.parse(manifest("1.7.5.1.2", "/dl/x.jar", SHA, 100, 1), BASE), "5 자리 버전");
        assertNull(UpdateManifest.parse(manifest("1.7.5", "/dl/x.jar", "xyz", 100, 1), BASE), "해시 형식");
        assertNull(UpdateManifest.parse(manifest("1.7.5", "/dl/x.jar", SHA.toUpperCase(), 100, 1), BASE), "해시는 소문자만");
        assertNull(UpdateManifest.parse(manifest("1.7.5", "/dl/x.jar", SHA, 0, 1), BASE), "크기 0");
        assertNull(UpdateManifest.parse(manifest("1.7.5", "/dl/x.jar", SHA, 65L << 20, 1), BASE), "64MB 초과");
        assertNull(UpdateManifest.parse("not json", BASE));
        assertNull(UpdateManifest.parse("[]", BASE));
    }

    @Test
    void 주소_규칙() {
        assertEquals(URI.create("https://signal.example/dl/a.jar"), UpdateManifest.resolve("/dl/a.jar", BASE));
        assertEquals(URI.create("https://other.example/a.jar"), UpdateManifest.resolve("https://other.example/a.jar", BASE));
        assertNull(UpdateManifest.resolve("http://other.example/a.jar", BASE), "평문 http 는 거절");
        assertNull(UpdateManifest.resolve("//evil.example/a.jar", BASE), "다른 호스트로 가는 //호스트 꼴은 거절");
        assertNull(UpdateManifest.resolve("file:///etc/passwd", BASE));
        assertNull(UpdateManifest.resolve(null, BASE));
        assertNull(UpdateManifest.resolve("not a uri", BASE));
    }

    @Test
    void 남의_키로_한_서명은_거절() throws Exception {
        KeyPair kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        byte[] body = manifest("9.9.9", "/dl/x.jar", SHA, 100, 1).getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(kp.getPrivate());
        s.update(body);
        byte[] sig = s.sign();
        assertFalse(UpdateManifest.signedByUs(body, sig), "임의의 키로 서명한 것은 우리 키가 아니다");
        assertNull(UpdateManifest.verify(Base64.getEncoder().encodeToString(body), Base64.getEncoder().encodeToString(sig)));
    }

    @Test
    void 비었거나_깨진_입력은_거절() {
        assertNull(UpdateManifest.verify(null, "x"));
        assertNull(UpdateManifest.verify("x", null));
        assertNull(UpdateManifest.verify("", ""));
        assertNull(UpdateManifest.verify("###", "###"));
    }
}
