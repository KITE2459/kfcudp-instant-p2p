package kfc.udp.client;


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

    /** CVE-2026-114938(Base64 디코더 AVX-512 VBMI 인트린식 힙 오버플로) 수정 버전 — 줄(주 버전)마다 하나. 이 이상이면 고쳐진 Java 다. */
    private JreGuard() { }

    /** 이 Java 가 고쳐졌는가(판정 불가면 true) — 판정은 코어(JreFix). 접속 정보(jf=)로 서버에도 알린다. */
    public static boolean isFixed() {
        return kfc.udp.core.JreFix.isFixed();
    }

    static void check() {
        if (isFixed()) return;
        int problem = kfc.udp.core.JreFix.problem();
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
}
