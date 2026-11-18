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
 * CVE-2026-114938(Base64 디코더) 도 같이 본다 — 이 PC 에서 취약 경로가 실제로 켜져 있을 때만(base64Exposed).
 */
public final class JreGuard {

    private static final String REASON_URL = "https://www.oracle.com/security-alerts/alert-cve-2026-91403.html";
    private static final String REASON_URL_BASE64 = "https://www.oracle.com/security-alerts/cspunov2026.html";
    private static final String DOWNLOAD_URL = "https://adoptium.net/temurin/releases/";
    private static final String CHAINS = "/assets/instant-p2p/emudhra-chains.txt";

    /** CVE-2026-114938(Base64 디코더 AVX-512 VBMI 인트린식 힙 오버플로) 수정 버전 — 줄(주 버전)마다 하나. 이 이상이면 고쳐진 Java 다. */
    private static final java.util.TreeMap<Integer, List<Integer>> BASE64_FIX = new java.util.TreeMap<>(java.util.Map.of(
            17, List.of(17, 0, 21, 1), 21, List.of(21, 0, 13, 1), 25, List.of(25, 0, 5, 1), 27, List.of(27, 0, 1, 1)));

    private static Integer problem; // null = 아직 안 봤다, 0 = 없음, 1 = eMudhra 불신 안 됨, 2 = Base64 인트린식 노출

    private JreGuard() { }

    /** 이 Java 가 고쳐졌는가(판정 불가면 true). 접속 정보(jf=)로 서버에도 알린다. */
    public static synchronized boolean isFixed() {
        if (problem == null) problem = !emudhraFixed() ? 1 : base64Exposed() ? 2 : 0;
        return problem == 0;
    }

    static void check() {
        if (isFixed()) return;
        String now = Runtime.version().toString();
        if (problem == 2) {
            throw new IllegalStateException(
                    "[instant-p2p] 이 PC 와 Java 는 보안 취약점(CVE-2026-114938, Base64 디코더 메모리 손상)에 노출돼 있어 게임을 시작할 수 없습니다 (현재 " + now + ", AVX-512 VBMI 사용 중).\n"
                            + "해결(둘 중 하나): ① Java 를 25.0.5.1 / 21.0.13.1 이상으로 업데이트 ② 런처의 JVM 인수에 -XX:-UseBASE64Intrinsics 를 추가(성능 영향 거의 없음)\n"
                            + "자세한 사유: " + REASON_URL_BASE64 + "\n\n"
                            + "[instant-p2p] This PC and Java are exposed to CVE-2026-114938 (Base64 decoder memory corruption; AVX-512 VBMI path is active), so the game cannot start (current " + now + ").\n"
                            + "Fix (either): (1) update Java to 25.0.5.1 / 21.0.13.1 or newer, or (2) add -XX:-UseBASE64Intrinsics to the launcher's JVM arguments (negligible performance cost).\n"
                            + "Details: " + REASON_URL_BASE64);
        }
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

    /**
     * CVE-2026-114938 에 지금 이 JVM 이 실제로 노출됐는가. 취약한 코드는 java.util.Base64 디코더의 AVX-512 VBMI 인트린식이라서, 그 경로가 <b>이 PC 에서 켜져 있을 때만</b>
     * 문제다 — UseBASE64Intrinsics 가 켜져 있고, UseAVX=3(AVX-512)이고, CPU 에 avx512_vbmi 가 있어야 한다. 하나라도 아니면 버전과 무관하게 안전하다(대부분의 PC).
     * 노출이면 수정 버전인지 본다(버전 번호뿐 — JIT 메모리 손상은 시험할 방법이 없다). 벤더가 다른 수정 빌드(Temurin 등)가 아직 없어도 -XX:-UseBASE64Intrinsics 로 풀린다.
     * 값을 못 읽으면 막지 않는다.
     */
    private static boolean base64Exposed() {
        try {
            var hs = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            if (!"true".equals(hs.getVMOption("UseBASE64Intrinsics").getValue())) return false;
            if (Integer.parseInt(hs.getVMOption("UseAVX").getValue()) < 3) return false;
            if (!cpuHasVbmi()) return false;
            List<Integer> cur = Runtime.version().version();
            var fix = BASE64_FIX.floorEntry(cur.get(0));
            return fix != null && compare(cur, fix.getValue()) < 0;
        } catch (Throwable e) {
            return false;
        }
    }

    /** CPU 기능 목록은 VM.info(진단 명령) 에 있다. 못 읽으면 AVX-512 이니 VBMI 도 있다고 보수적으로 본다. */
    private static boolean cpuHasVbmi() {
        try {
            var srv = java.lang.management.ManagementFactory.getPlatformMBeanServer();
            String info = (String) srv.invoke(new javax.management.ObjectName("com.sun.management:type=DiagnosticCommand"), "vmInfo",
                    new Object[]{null}, new String[]{String[].class.getName()});
            return info.toLowerCase().contains("avx512_vbmi") || info.toLowerCase().contains("avx512vbmi");
        } catch (Throwable e) {
            return true;
        }
    }

    /** 부분이 모자라면 0 으로 본다(25.0.5 == 25.0.5.0.0). */
    static int compare(List<Integer> a, List<Integer> b) {
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int x = i < a.size() ? a.get(i) : 0, y = i < b.size() ? b.get(i) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static boolean emudhraFixed() {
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
