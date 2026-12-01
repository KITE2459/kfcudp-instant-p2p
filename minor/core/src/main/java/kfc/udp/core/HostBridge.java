package kfc.udp.core;

import kfc.udp.core.quic.QuicHost;
import kfc.udp.core.room.PublicRoomAnnouncer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 방장(호스트) 쪽 전송 파사드 — 클라이언트 모드(싱글 월드를 LAN 으로 연 방)와 서버 어댑터(Fabric 서버·Velocity)가 같이 쓴다.
 * 마인크래프트를 모르므로 어디서든 {@link Core#install} 만 해 두면 된다. 원래 클라이언트의 QuicBridge 안에 있던 것을 코어로 옮겼다.
 */
public final class HostBridge {

    private static final Logger LOG = LoggerFactory.getLogger("quic-bridge");

    private static volatile QuicHost host;

    /** 공개 방 목록 announcer — 방 열 때 "공개 허용"이면 같이 시작하고 닫을 때 같이 멈춘다. */
    private static final PublicRoomAnnouncer publicRoomAnnouncer = new PublicRoomAnnouncer();

    private HostBridge() {}

    /** 방장 연결(터널)이 열려 있는가. */
    public static boolean isHosting() {
        return host != null;
    }

    /** 방장 기록(HostEventLog) 한 건을 서버로 — 열린 방이 없으면 버린다. */
    public static void hostLog(String eventJson) {
        QuicHost h = host;
        if (h != null) h.sendHostLog(eventJson);
    }

    /** {@code target}("host:port")으로 오는 TCP 를 방 코드의 터널로 연다. 시작이 실패하면 예외(시그널링 거절 등) — 잡은 자원은 놓는다. */
    public static void startHost(String roomId, String target) throws Exception {
        startHost(roomId, target, null);
    }

    /** hostKey 가 있으면 방 코드를 지키는 열쇠로 쓴다(고정 코드 서버 — QuicHost.useHostKey). */
    public static void startHost(String roomId, String target, String hostKey) throws Exception {
        stopHost();
        Core.env().onSessionStart(); // 역할 배지·접속 안내가 접속 직후 바로 맞도록 미리 받아 둔다
        LOG.debug("[QUIC] starting host target={}", target);
        CoreEnv env = Core.env();
        String[] turn = env.auth().turnCredentials();
        // TURN 주소는 계정이 없어도 넘긴다 — 들어온 연결이 중계를 거쳤는지 주소로 판정하는 데 쓴다
        // (접속자 쪽 allocation 으로 오면 방장에게 계정이 없어도 출처는 coturn 이다). 계정이 없으면 enableTurn 이 건너뛴다.
        QuicHost h = new QuicHost(roomId, target, env.signalingUrl(), env.stunUrl(),
                env.turnUrl(), turn != null ? turn[0] : null, turn != null ? turn[1] : null,
                env.hostHooks());   // 「중계 통신 강제」는 접속자마다 hostHooks().relayOnlyNow() 로 읽는다
        h.useHostKey(hostKey);
        host = h;
        try {
            h.start();
        } catch (Exception e) {
            // 시작이 도중에 실패하면(시그널링 거절·차단 등) 이미 잡은 중계 자리를 놓는다 — 안 그러면 다음에 방을 열거나
            // 게임을 끌 때까지 갱신되며 남는다.
            h.close();
            throw e;
        }
    }

    /** 방 설정이 바뀌었다 — 서버의 호스트 로그에 새 구간을 남기도록 알린다. 방이 안 열려 있으면 아무 일도 없다. */
    public static void roomInfoChanged() {
        QuicHost h = host;
        if (h != null) h.pushRoomInfo();
    }

    /** 방장의 밴·허용 목록이 바뀌었다 — 서버에 다시 알린다. */
    public static void aclChanged() {
        QuicHost h = host;
        if (h != null) h.pushAcl();
    }

    public static void stopHost() {
        QuicHost h = host;
        if (h != null) {
            h.close();
            host = null;
        }
        unpublishPublicRoom();
    }

    public static boolean isHostActive() {
        return host != null;
    }

    /** 지금 활성화된 호스트 인스턴스를 식별하는 토큰(단순 참조). */
    public static Object currentHostToken() {
        return host;
    }

    /**
     * token이 여전히 현재 활성 호스트일 때만 중지한다. 방을 연달아 열면 이전 방을 닫으려던
     * 지연 종료 스레드가 그 사이 새로 열린 방을 대신 죽이는 걸 막기 위한 것이다.
     */
    public static void stopHostIfCurrent(Object token) {
        if (token != null && token == host) stopHost();
    }

    // ── 공개 방 목록 (전송 방식과 무관) ───────────────────────────────────────

    /** 방을 공개 목록에 올리거나 이미 올라와 있으면 정보를 갱신한다 — 방 코드·채널이 그대로면 재접속 없이 메시지만 보낸다. */
    public static void publishPublicRoom(String roomCode, String title, String hostNickname, String hostUuid,
                                         int currentPlayers, int maxPlayers) {
        publicRoomAnnouncer.publish(roomCode, title, hostNickname, hostUuid, currentPlayers, maxPlayers);
    }

    public static void unpublishPublicRoom() {
        publicRoomAnnouncer.stop();
    }

    /** 밴(=차단) 목록이 바뀌면 부른다 — 공개된 방이 있으면 즉시 재공지한다. */
    public static void republishPublicRoomIfActive() {
        publicRoomAnnouncer.republishNow();
    }

    /** 공개 방 인원(현재/최대)이 바뀔 때마다 — 재접속 없이 메시지만 보낸다. */
    public static void updatePublicRoomPlayerCount(int currentPlayers, int maxPlayers) {
        publicRoomAnnouncer.updatePlayerCount(currentPlayers, maxPlayers);
    }
}
