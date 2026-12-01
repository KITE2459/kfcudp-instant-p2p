package kfc.udp.client;

import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.client.quic.QuicBridge;
import kfc.udp.client.signaling.BuildProof;
import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.util.L10n;
import kfc.udp.client.util.P2PConfig;
import kfc.udp.core.AuthProvider;
import kfc.udp.core.CoreEnv;
import kfc.udp.core.PublicRoomEnv;
import kfc.udp.core.quic.HostHooks;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** 클라이언트 모드가 코어에 제공하는 환경 — 마인크래프트·설정·인증을 아는 코드는 전부 여기 걸려 있다. */
public final class ClientCoreEnv implements CoreEnv {

    private static final AuthProvider AUTH = new AuthProvider() {
        @Override public String ensureToken() { return MojangAuth.ensureToken(); }
        @Override public void invalidate() { MojangAuth.invalidate(); }
        @Override public String[] turnCredentials() { return MojangAuth.turnCredentials(); }
        @Override public String withToken(String url) { return MojangAuth.withToken(url); }
    };

    private static final PublicRoomEnv PUBLIC = new PublicRoomEnv() {
        @Override public String announcedChannel() { return P2PConfig.announcedChannel(); }
        @Override public boolean channelAnd() { return P2PConfig.isChannelAnd(); }
        @Override public String bannedPlayerHashes(String roomCode) { return P2PBanManager.encodeBannedPlayerHashes(roomCode); }
    };

    /** 방장 쪽이 게임에 기대는 부분 — 예전 QuicBridge.GAME_HOOKS. */
    private static final HostHooks HOOKS = new HostHooks() {
        @Override public boolean relayOnlyNow() { return P2PConfig.isRelayOnly(); }
        @Override public String authToken() { return MojangAuth.ensureToken(); }
        @Override public void authRejected() { MojangAuth.invalidate(); }
        @Override public String clientInfo() { return ClientCoreEnv.info(); }
        @Override public String roomInfo() { return KfcudpClient.roomInfoJson(); }
        @Override public String roomAcl() { return P2PBanManager.aclJson(); }
        @Override public void onSignaling(boolean up, String reason) { KfcudpClient.onSignalingState(up, reason); }
        @Override public void onFloodDefense(boolean on) { KfcudpClient.onFloodDefense(on); }
        @Override public void onServerNotice(String notice) { KfcudpClient.onServerNotice(notice); }
        @Override public String chatWindow(long fromMs, long toMs, String room) { return QuicBridge.chatWindowJson(fromMs, toMs, room); }
        @Override public com.google.gson.JsonArray signTexts(com.google.gson.JsonArray items) { return kfc.udp.client.hostlog.SignSnapshot.hostAnswer(items); }
        @Override public com.google.gson.JsonArray bookHashes(com.google.gson.JsonArray items) { return kfc.udp.client.hostlog.BookSnapshot.hostAnswer(items); }
        @Override public void registerTunnelPort(int localPort, String realIp) { P2PBanManager.registerTunnelPort(localPort, realIp); }
        @Override public void unregisterTunnelPort(int localPort) { P2PBanManager.unregisterTunnelPort(localPort); }
        @Override public void registerTunnelType(int localPort, java.util.function.Supplier<Boolean> relayed) { P2PBanManager.registerTunnelType(localPort, relayed); }
        @Override public void registerConnectionType(String realIp, boolean usesRelay) { P2PBanManager.registerConnectionType(realIp, usesRelay); }
        @Override public String onlinePlayerHashes(String roomId) { return P2PBanManager.encodeOnlinePlayerHashes(roomId); }
    };

    @Override public String modVersion() { return P2PConfig.MOD_VERSION; }
    @Override public String mcVersion() { return P2PConfig.MC_VERSION; }
    @Override public String signalingUrl() { return P2PConfig.SIGNALING_URL; }
    @Override public String signalingHttpUrl() { return P2PConfig.SIGNALING_HTTP_URL; }
    @Override public String stunUrl() { return P2PConfig.STUN_URL; }
    @Override public String turnUrl() { return P2PConfig.TURN_URL; }
    @Override public boolean relayOnly() { return P2PConfig.isRelayOnly(); }
    @Override public AuthProvider auth() { return AUTH; }
    @Override public String t(String key) { return L10n.t(key); }
    @Override public String clientInfo() { return info(); }
    @Override public HostHooks hostHooks() { return HOOKS; }
    @Override public PublicRoomEnv publicRoom() { return PUBLIC; }

    @Override public void onSessionStart() { kfc.udp.client.room.Roles.refreshAsync(); }
    @Override public void onRoomBusyWait(int waitSec, int maxSec) { KfcudpClient.onRoomBusyWait(waitSec, maxSec); }
    @Override public void onReject(String code) {
        if (code.startsWith("need-consent-")) { // 이 PC 의 기록을 지워, 두 화면에 들어갈 때 동의서가 다시 뜬다
            kfc.udp.client.gui.consent.PublicConsent.forget("host");
            kfc.udp.client.gui.consent.PublicConsent.forget("join");
        }
    }

    /** 서버 접속 기록용 버전 정보 — 모드·마크 버전·자바·jar 해시(관리 화면에서 어떤 버전이 쓰이는지 보려고). */
    static String info() {
        return "v=" + enc(P2PConfig.MOD_VERSION)
                + "&mc=" + enc(P2PConfig.MC_VERSION)
                + "&j=" + enc(Runtime.version().toString())
                + "&jf=" + (JreGuard.isFixed() ? 1 : 0) // CVE 수정 여부(JreGuard) — 서버는 이게 1이면 j= 버전 표를 보지 않는다
                + "&b=" + BuildProof.sha256(); // 내 jar 해시 — 공식 빌드 대조용 신호(BuildProof)
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
