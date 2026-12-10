package kfc.udp.core.quic;

import kfc.udp.core.Core;
import kfc.udp.core.HostBridge;
import kfc.udp.core.CoreEnv;
import kfc.udp.core.quic.QuicClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ServerSocket;

/**
 * P2P 전송 파사드 — 주소 프리픽스({@code quic.})를 보고 초대 코드를 뽑아 접속하는 지점.
 * <p>
 * 예전 {@code WebRtcBridge}를 대체한다. WebRTC(libwebrtc)는 QUIC이 검증된 뒤 통째로 지웠고,
 * 그때 이 클래스가 겸하고 있던 <b>공개 방 목록</b>도 같이 넘어왔다 —
 * 전송 방식과 무관한 기능이라 남아야 했다.
 * <p>
 * 이름이 {@code Quic}으로 시작하는데 공개 방 목록까지 들고 있는 건 어색하지만, 호출부 30여 곳을
 * 다시 고치는 값어치는 없다고 보고 그대로 뒀다.
 */
public final class QuicBridge {

    public static final Logger LOG = LoggerFactory.getLogger("quic-bridge");

    /** 마크가 붙을 로컬 루프백 포트. 이미 쓰이고 있으면 findFreePort 가 임의 포트로 넘어간다. */
    private static final int LOCAL_PORT = 25566;

    private static volatile QuicClient client;


    private QuicBridge() {}

    /**
     * 초대 코드로 쓸 수 있는 글자 — {@code KfcudpClient.CODE_CHARS} 가 대문자·숫자만 쓰므로
     * 그 범위로만 받는다. 길이는 넉넉히 둔다(코드 규칙이 바뀌어도 여기서 막히지 않게).
     */
    private static final java.util.regex.Pattern CODE = java.util.regex.Pattern.compile("[A-Z0-9]{4,32}");
    private static final java.util.regex.Pattern BARE_CODE = java.util.regex.Pattern.compile("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}");

    /**
     * {@code quic.<코드>} 에서 방 코드를 뽑는다. 코드가 아니면 <b>null</b> — 그러면 바닐라가
     * 평소처럼 주소로 취급해 자기 오류를 띄운다.
     * <p>
     * 검사를 여기서 하는 이유 — 코드는 시그널링 WS 경로에 그대로 들어간다. 예전엔 걸러지지 않아
     * 공백이 섞인 값("I go")이 들어오면 {@code Illegal character in path} 예외가 접속 실패 사유로
     * 그대로 노출됐다. 진입점이 여럿이라(초대 코드 화면·방 목록·직접 연결) 소비하는 이 한 곳에서
     * 막는 게 확실하다.
     * <p>
     * 소문자는 대문자로 올려 준다 — 코드는 대문자로만 만들어지므로 붙여넣기 실수로 실패할 이유가 없다.
     */
    public static String parseRoomId(String address) {
        if (address == null) return null;
        String trimmed = address.trim();
        // 접두사 없이 코드만 붙여 넣은 경우 — 마크 기본 직접 접속 화면에 코드만 치는 실수가 흔하다. 그대로 두면 바닐라가 그 글자를 호스트 이름으로 보고 DNS 를 몇 초 두드리다 실패한다.
        // 오탐을 피하려고 아주 좁게 본다: 우리가 만드는 코드와 같은 모양(10자, 헷갈리는 글자 뺀 대문자·숫자, 글자와 숫자가 모두 있음)일 때만.
        if (BARE_CODE.matcher(trimmed).matches() && trimmed.chars().anyMatch(Character::isDigit) && trimmed.chars().anyMatch(Character::isLetter)) return trimmed;
        if (!trimmed.startsWith("quic.")) return null;
        String code = trimmed.substring("quic.".length()).trim()
                .toUpperCase(java.util.Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            LOG.warn("[QUIC] 초대 코드 형식이 아니다 — 일반 주소로 넘긴다 (길이 {})", code.length());
            return null;
        }
        return code;
    }

    /** @return 마크 클라이언트가 접속할 로컬 포트 */
    public static int start(String roomId) throws Exception {
        stop();
        Core.env().onSessionStart(); // 역할 배지·접속 안내가 접속 직후 바로 맞도록 미리 받아 둔다 (1.4 에서 빠졌던 호출)
        int port = findFreePort();
        LOG.debug("[QUIC] starting client port={}", port);
        CoreEnv env = Core.env();
        QuicClient c = new QuicClient(roomId, port, env.signalingUrl(), env.stunUrl(), null, null, null,
                env.relayOnly());   // 「중계 통신 강제」 체크박스 값
        c.info = env.clientInfo();
        c.prepare = () -> { // 화면 스레드에서 부르는 곳이라 네트워크를 기다리는 두 가지는 연결 스레드로 넘긴다(보통은 미리 받아 둔 값이라 바로 온다)
            String[] turn = env.auth().turnCredentials();
            if (turn != null) c.useTurn(env.turnUrl(), turn[0], turn[1]);
            c.authToken = env.auth().ensureToken(); // 서버가 접속자에게도 토큰을 요구한다 — 남아 있으면 네트워크 없이 그대로 준다
        };
        c.onRoomBusy = env::onRoomBusyWait; // 방 입장 대기를 접속 화면에
        c.onAuthRejected = env.auth()::invalidate; // 서버가 토큰을 거절하면(401) 버려서 다음 접속이 새로 받게
        client = c;
        c.start();
        return port;
    }

    /** 지금 접속해 있는 방(접속자 쪽)의 코드, 없으면 null. */
    public static String joinedRoomCode() {
        QuicClient c = client;
        return c != null ? c.roomId() : null;
    }

    public static void stop() {
        QuicClient c = client;
        if (c != null) {
            c.close();
            client = null;
        }
    }

    /** 신고 교차 확인 — 서버가 물은 시간대의 채팅(최근 150줄, 한 줄 200자까지 — 서버의 메시지 한도 안에 들게). */
    public static String chatWindowJson(long fromMs, long toMs, String room) {
        java.util.List<kfc.udp.core.chat.ChatContext.Line> lines = kfc.udp.core.chat.ChatContext.window(fromMs, toMs, room);
        if (lines.size() > 150) lines = lines.subList(lines.size() - 150, lines.size());
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (kfc.udp.core.chat.ChatContext.Line l : lines) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("t", l.t());
            o.addProperty("from", l.from());
            o.addProperty("line", l.text().length() > 200 ? l.text().substring(0, 200) : l.text());
            arr.add(o);
        }
        return arr.toString();
    }

    // ── 방장 쪽은 코어(HostBridge)로 옮겼다 — 호출부 40여 곳을 그대로 두려고 얇게 위임만 한다 ──
    public static void hostLog(String eventJson) { HostBridge.hostLog(eventJson); }
    public static void startHost(String roomId, String target) throws Exception { HostBridge.startHost(roomId, target); }
    public static void roomInfoChanged() { HostBridge.roomInfoChanged(); }
    public static void aclChanged() { HostBridge.aclChanged(); }
    public static void stopHost() { HostBridge.stopHost(); }
    public static boolean isHostActive() { return HostBridge.isHostActive(); }
    public static Object currentHostToken() { return HostBridge.currentHostToken(); }
    public static void stopHostIfCurrent(Object token) { HostBridge.stopHostIfCurrent(token); }
    public static void publishPublicRoom(String roomCode, String title, String hostNickname, String hostUuid, int currentPlayers, int maxPlayers) {
        HostBridge.publishPublicRoom(roomCode, title, hostNickname, hostUuid, currentPlayers, maxPlayers);
    }
    public static void unpublishPublicRoom() { HostBridge.unpublishPublicRoom(); }
    public static void republishPublicRoomIfActive() { HostBridge.republishPublicRoomIfActive(); }
    public static void updatePublicRoomPlayerCount(int currentPlayers, int maxPlayers) { HostBridge.updatePublicRoomPlayerCount(currentPlayers, maxPlayers); }

    /** 지금 진행 중인 quic 조인 세션의 연결 방식. null = quic 세션이 없거나 아직 안 붙음.
     * 호출부는 {@code != null}을 "우리 방의 접속자 세션인지" 판별에도 쓴다(KfcudpClient). */
    public static Boolean getActiveConnectionUsesRelay() {
        QuicClient c = client;
        return c != null ? c.usesRelay() : null;
    }

    private static int findFreePort() {
        try (ServerSocket ignored = new ServerSocket(LOCAL_PORT)) { return LOCAL_PORT; }
        catch (IOException e) {
            try (ServerSocket s = new ServerSocket(0)) { return s.getLocalPort(); }
            catch (IOException ex) { return LOCAL_PORT; }
        }
    }
}
