package kfc.udp.client;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 보안 취약점이 있는 Java 에서는 게임을 시작하지 않는다. fabric.mod.json 의 java 의존성은 주 버전(예: 25)만 비교해서 "25.0.5.0.2 이상" 같은 세부 버전은 못 건다 —
 * 그래서 모드가 시작할 때 직접 확인하고, 모자라면 예외로 게임을 멈춘다(Fabric 이 오류 창에 이 메시지를 그대로 보여 준다).
 * Java 줄(주 버전)마다 고쳐진 버전이 다르므로 표로 둔다. 내 주 버전 이하 중 가장 큰 줄의 최소 버전과 비교한다
 * (표에 없는 22~24 는 21 줄, 26 이상은 25 줄 기준; 표의 가장 낮은 줄보다 낮으면 막는다). 서버(javaguard.go)와 같은 규칙이다.
 */
final class JreGuard {

    /** 주 버전 → 이 버전 이상이어야 한다. 줄이 추가되면 여기에 한 줄만 더하면 된다. */
    private static final Map<Integer, String> MIN = new TreeMap<>(Map.of(21, "21.0.13.0.2", 25, "25.0.5.0.2"));
    private static final String REASON_URL = "https://www.oracle.com/security-alerts/alert-cve-2026-91403.html";
    private static final String DOWNLOAD_URL = "https://www.oracle.com/java/technologies/downloads/";

    private JreGuard() { }

    static void check() {
        Runtime.Version v = Runtime.version();
        String need = needFor(v.version());
        if (need == null || compare(v.version(), parse(need)) >= 0) return;
        String now = v.toString();
        throw new IllegalStateException(
                "[instant-p2p] 보안 취약점(CVE-2026-91403)이 있는 Java 버전이라 게임을 시작할 수 없습니다 (현재 " + now + ", 필요 " + need + " 이상).\n"
                        + "Java 를 업데이트한 뒤 다시 실행하세요.\n"
                        + "내려받기: " + DOWNLOAD_URL + "\n"
                        + "자세한 사유: " + REASON_URL + "\n\n"
                        + "[instant-p2p] This Java version has a security vulnerability (CVE-2026-91403), so the game cannot start (current " + now
                        + ", required " + need + " or newer).\n"
                        + "Update Java and restart.\n"
                        + "Download: " + DOWNLOAD_URL + "\n"
                        + "Details: " + REASON_URL);
    }

    /** 이 Java 가 넘어야 할 최소 버전, 없으면(가장 낮은 줄보다 낮다) 가장 낮은 줄의 기준. */
    private static String needFor(List<Integer> cur) {
        String need = null;
        for (Map.Entry<Integer, String> e : MIN.entrySet()) {
            if (e.getKey() <= cur.get(0)) need = e.getValue();
        }
        return need != null ? need : MIN.values().iterator().next();
    }

    private static List<Integer> parse(String v) {
        return java.util.Arrays.stream(v.split("\\.")).map(Integer::parseInt).toList();
    }

    /** 부분이 모자라면 0 으로 본다(25.0.5 == 25.0.5.0.0). */
    static int compare(List<Integer> a, List<Integer> b) {
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int x = i < a.size() ? a.get(i) : 0, y = i < b.size() ? b.get(i) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }
}
