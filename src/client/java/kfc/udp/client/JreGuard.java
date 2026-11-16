package kfc.udp.client;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.CertPathBuilder;
import java.security.cert.CertStore;
import java.security.cert.CertificateFactory;
import java.security.cert.CollectionCertStoreParameters;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * CVE-2026-91403(eMudhra 중간 CA 개인키 유출) 이 고쳐지지 않은 Java 에서는 게임을 시작하지 않는다.
 * 고치는 방식이 벤더마다 다르다 — Oracle·Corretto·Zulu 는 JDK 의 blocked.certs 에 인증서 지문을 넣고, Temurin 은 cacerts 에서 루트를 뺀다 — 그래서 버전 번호나
 * 파일 내용을 보지 않고 결과를 본다: 침해된 중간 CA 가 발급한 공식 시험 체인(emudhra.we-have-a-problem.com 의 chains.zip, 리소스 emudhra-chains.txt)을 내 JDK 의
 * 기본 신뢰 저장소로 검증해서 하나라도 통과하면 고쳐지지 않은 Java 다. 네트워크도 공격도 쓰지 않는다(체인은 jar 안에 있다).
 * 시험 체인의 리프는 만료되므로 검증 기준 시각은 체인 안 인증서 중 가장 늦은 notBefore 다음 날로 고정한다.
 * 신뢰 저장소를 못 읽는 등 판정할 수 없는 런타임은 막지 않는다.
 */
public final class JreGuard {

    private static final String REASON_URL = "https://www.oracle.com/security-alerts/alert-cve-2026-91403.html";
    private static final String DOWNLOAD_URL = "https://adoptium.net/temurin/releases/";
    private static final String CHAINS = "/assets/instant-p2p/emudhra-chains.txt";

    private static Boolean fixed; // null = 아직 안 봤다

    private JreGuard() { }

    /** 이 Java 가 고쳐졌는가(판정 불가면 true). 접속 정보(jf=)로 서버에도 알린다. */
    public static synchronized boolean isFixed() {
        if (fixed == null) fixed = compute();
        return fixed;
    }

    static void check() {
        if (isFixed()) return;
        String now = Runtime.version().toString();
        throw new IllegalStateException(
                "[instant-p2p] 보안 취약점(CVE-2026-91403, 침해된 eMudhra 인증서 신뢰)이 고쳐지지 않은 Java 라서 게임을 시작할 수 없습니다 (현재 " + now + ").\n"
                        + "Java 를 최신 보안 패치 버전으로 업데이트한 뒤 다시 실행하세요.\n"
                        + "내려받기: " + DOWNLOAD_URL + "\n"
                        + "자세한 사유: " + REASON_URL + "\n\n"
                        + "[instant-p2p] This Java does not include the fix for CVE-2026-91403 (it still trusts the compromised eMudhra certificates), so the game cannot start (current " + now + ").\n"
                        + "Update Java to the latest security release and restart.\n"
                        + "Download: " + DOWNLOAD_URL + "\n"
                        + "Details: " + REASON_URL);
    }

    private static boolean compute() {
        try {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);
            Set<TrustAnchor> anchors = new HashSet<>();
            for (var tm : tmf.getTrustManagers()) {
                if (tm instanceof X509TrustManager x) for (X509Certificate c : x.getAcceptedIssuers()) anchors.add(new TrustAnchor(c, null));
            }
            if (anchors.isEmpty()) return true; // 신뢰 저장소가 비었다 — 판정 불가

            String text;
            try (InputStream in = JreGuard.class.getResourceAsStream(CHAINS)) {
                if (in == null) return true;
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            for (String chain : text.split("(?m)^# chain.*$")) {
                if (!chain.contains("BEGIN CERTIFICATE")) continue;
                List<X509Certificate> certs = new ArrayList<>();
                for (var c : cf.generateCertificates(new ByteArrayInputStream(chain.getBytes(StandardCharsets.UTF_8)))) certs.add((X509Certificate) c);
                if (accepts(anchors, certs)) return false;
            }
            return true;
        } catch (Exception e) {
            return true; // 판정 못 하면 막지 않는다
        }
    }

    /** 리프(첫 인증서)가 나머지를 중간 인증서로 써서 이 신뢰 앵커까지 이어지는가. 폐지 확인은 끈다(오프라인). */
    private static boolean accepts(Set<TrustAnchor> anchors, List<X509Certificate> certs) throws Exception {
        long t = 0;
        for (X509Certificate c : certs) t = Math.max(t, c.getNotBefore().getTime());
        X509CertSelector leaf = new X509CertSelector();
        leaf.setCertificate(certs.get(0));
        PKIXBuilderParameters p = new PKIXBuilderParameters(anchors, leaf);
        p.setRevocationEnabled(false);
        p.setDate(new Date(t + 86_400_000L));
        p.addCertStore(CertStore.getInstance("Collection", new CollectionCertStoreParameters(certs)));
        try {
            CertPathBuilder.getInstance("PKIX").build(p);
            return true;
        } catch (java.security.cert.CertPathBuilderException e) {
            return false;
        }
    }
}
