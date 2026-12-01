package kfc.udp.client.signaling;

import kfc.udp.core.signaling.VillasMsg;
import kfc.udp.client.util.P2PConfig;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * 시그널링 서버가 알려주는 배포 버전과 내 버전을 비교한다.
 * <p>
 * <b>내가 더 낮을 때만</b> 안내를 띄운다. 같거나 높으면 아무 말도 하지 않는다 — 개발 중인 빌드가
 * 배포본보다 앞서는 게 정상이고, 그때마다 경고가 뜨면 방해만 된다.
 * <p>
 * 서버 쪽은 {@code /home/opc/instant-p2p/version.json} 을 읽어 {@code /api/v1/version} 으로 내려준다.
 * 파일이 없거나 깨져 있으면 서버가 빈 객체를 주고, 그러면 이 기능은 그냥 꺼진다 — 버전 안내
 * 때문에 접속이 막히면 안 된다.
 */
public final class ModVersionCheck {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-version");

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /** null = 아직 모름 또는 확인 불가. true = 내 버전이 배포본보다 낮다. */
    private static volatile Boolean outdated;
    /** 서버가 함께 내려준 추가 안내(비어 있을 수 있다). */
    private static volatile String notice = "";
    private static volatile String latest = "";
    /** 새 버전을 받을 페이지(https:// 만). 없으면 빈 문자열 — 그러면 안내는 뜨지만 눌러도 아무 일도 없다. */
    private static volatile String url = "";
    /** 서명이 확인된 자동 업데이트 정보(내 버전보다 높을 때만). 없으면 null — 그러면 예전처럼 안내와 다운로드 링크만 띄운다. */
    private static volatile kfc.udp.client.update.UpdateManifest update;

    private ModVersionCheck() {}

    /** 이번 게임에서 서버의 답을 한 번이라도 받았는가. */
    private static volatile boolean answered = false;

    /** 앞 세 자리가 내 버전과 같은가(1.7.4.x 사이) — 호환되는 패치라 게임 중에는 알리지 않는다. */
    public static boolean isPatchOnly(String version) {
        return kfc.udp.core.PublicRoomIds.compatVersion(version).equals(kfc.udp.core.PublicRoomIds.compatVersion(P2PConfig.MOD_VERSION));
    }

    /** 게임을 켠 뒤 처음 받은 답만 패치를 반영한다 — 켜져 있는 동안 서버에 올라온 패치는 다음에 켤 때 알게 된다. */
    static boolean ignore(boolean answeredBefore, String current) {
        return answeredBefore && isPatchOnly(current);
    }

    public static boolean isOutdated() {
        return Boolean.TRUE.equals(outdated);
    }

    /** 서버가 알려준 최신 버전 — 안내 문구에 넣는다. 모르면 빈 문자열. */
    public static String latestVersion() {
        return latest;
    }

    public static String notice() {
        return notice;
    }

    /** 채팅 안내와 방 목록 배너를 누르면 여는 주소. 모르면 빈 문자열. */
    public static String downloadUrl() {
        return url;
    }

    /** [업데이트] 버튼으로 받을 수 있는 새 버전(서명 확인됨). 없으면 null. */
    public static kfc.udp.client.update.UpdateManifest update() {
        return update;
    }

    /**
     * "새 버전을 알려야 한다" — 서명이 확인된 새 버전이 있고 아직 받아 두지 않았다. 타이틀 좌측 하단 버튼과 업데이트 제안이 같은 조건을 쓴다
     * (방 목록 배너는 서명 없는 옛 안내도 띄워야 해서 {@link #isOutdated()} 를 따로 쓴다).
     */
    public static boolean updatePending() {
        return update != null && kfc.udp.client.update.ModUpdater.phase() != kfc.udp.client.update.ModUpdater.Phase.READY;
    }

    /**
     * <b>지금</b> 서버에 물어보고 끝나면 {@code then} — 방을 열 때·들어갈 때 부른다(roles.json 처럼). 게임을 켤 때
     * 한 번만 물으면, 켠 채로 서버의 version.json 을 올려도 안내가 안 떴다. 네트워크라 별도 스레드에서 돌고,
     * 실패해도 조용히 넘어간다(그러면 안내 없이 then 만 부른다).
     */
    public static void checkAsync(Runnable then) {
        Thread t = new Thread(() -> {
            refresh();
            then.run();
        }, "instant-p2p-version-check");
        t.setDaemon(true);
        t.start();
    }

    private static void refresh() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/version"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return;

            String current = VillasMsg.field(res.body(), "current");
            if (current == null || current.isBlank()) { // 서버에 설정이 없다 = 기능 꺼짐
                outdated = false;
                update = null; // 지난번에 받아 둔 정보가 남아 알림이 계속 뜨지 않게
                return;
            }

            boolean answeredBefore = answered;
            answered = true;
            if (ignore(answeredBefore, current)) return;
            latest = current;
            String n = VillasMsg.field(res.body(), "notice");
            notice = n != null ? n : "";
            url = httpsOrEmpty(VillasMsg.field(res.body(), "url"));
            update = kfc.udp.client.update.UpdateManifest.verify(VillasMsg.field(res.body(), "manifest"), VillasMsg.field(res.body(), "sig"));

            boolean old = compare(P2PConfig.MOD_VERSION, current) < 0;
            outdated = old;
            // 최신이면 로그도 남기지 않는다 — 정상 상태를 매번 찍을 이유가 없다.
            if (old) LOG.info("[version] 배포본은 {}, 내 버전은 {} — 구버전 안내를 띄운다", current, P2PConfig.MOD_VERSION);
        } catch (Exception e) {
            LOG.debug("[version] 확인 실패(무시): {}", e.getMessage());
        }
    }

    // 서버도 https 만 내려주지만, 누르면 브라우저를 여는 값이라 여기서 한 번 더 거른다(다른 시그널링 주소를 찌른 빌드 대비).
    private static String httpsOrEmpty(String s) {
        if (s == null || !s.startsWith("https://")) return "";
        try {
            return URI.create(s).getHost() != null ? s : "";
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /**
     * 점으로 나눈 숫자 버전 비교 — 서버의 {@code compareVersions} 와 같은 규칙이어야 한다.
     * 자리 수가 달라도 되고("1.3" == "1.3.0"), 숫자가 아닌 꼬리는 무시한다("1.3-rc1" == "1.3").
     */
    public static int compare(String a, String b) {
        String[] as = a.split("\\."), bs = b.split("\\.");
        int n = Math.max(as.length, bs.length);
        for (int i = 0; i < n; i++) {
            int d = Integer.compare(numAt(as, i), numAt(bs, i));
            if (d != 0) return d;
        }
        return 0;
    }

    private static int numAt(String[] parts, int i) {
        if (i >= parts.length) return 0;
        String s = parts[i].trim();
        int end = 0;
        while (end < s.length() && Character.isDigit(s.charAt(end))) end++;
        if (end == 0) return 0;
        try {
            return Integer.parseInt(s.substring(0, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
