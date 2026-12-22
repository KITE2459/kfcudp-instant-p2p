package kfc.udp.core.server;

import com.google.gson.JsonObject;
import kfc.udp.core.AuthProvider;
import kfc.udp.core.CoreEnv;
import kfc.udp.core.PublicRoomEnv;
import kfc.udp.core.auth.McSession;
import kfc.udp.core.auth.ServerAccount;
import kfc.udp.core.auth.SessionAuth;
import kfc.udp.core.quic.HostHooks;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 서버 어댑터용 코어 환경 — 설정 파일({@link ServerConfig})과 어댑터({@link ServerPlatform})에서 값을 읽는다.
 * 신원은 운영자 계정이다: 정품 로그인 세션을 보관해 쓰거나(아직 없음), 시험 서버에서는 설정의 offlineName 으로 서버의 오프라인 예외 목록을 통과한다.
 */
final class ServerCoreEnv implements CoreEnv {

    private final ServerConfig cfg;
    private final ServerPlatform platform;
    private final SessionAuth auth;
    private final ServerAccount account;
    private final HostHooks hooks;
    /** 터널 로컬 포트 → 접속자 실제 IP. 메모리에만 두고 어디에도 찍지 않는다(IP 밴 확인용). */
    final java.util.concurrent.ConcurrentHashMap<Integer, String> tunnelIps = new java.util.concurrent.ConcurrentHashMap<>();
    /** IP 밴 목록 — 키 파일을 못 만들면 null(IP 밴 기능만 꺼진다). */
    final IpBanList bans;

    /** 개발 하니스 전용 — 이미 받아 둔 정품 세션으로 로그인 흐름 뒤쪽(동의·방 열기)을 시험한다. 패키지 전용이라 어댑터는 못 쓴다(ServerProbe 만 채운다). */
    static volatile McSession devSession;

    ServerCoreEnv(ServerConfig cfg, ServerPlatform platform) {
        this.cfg = cfg;
        this.platform = platform;
        IpBanList b = null;
        try {
            b = new IpBanList(platform.configDir(), cfg.serverId);
        } catch (java.io.IOException e) {
            platform.log("WARN", "IP 밴 목록을 열지 못했다(IP 밴 기능이 꺼진다): " + e.getMessage());
        }
        this.bans = b;
        this.account = new ServerAccount(platform.configDir(), cfg.serverId, () -> cfg.msClientId);
        McSession session = devSession != null ? devSession : new McSession() {   // 로그인해 둔 정품 계정이 있으면 그걸, 없으면 시험용 오프라인 이름(서버의 예외 목록만 통과)
            @Override public UUID uuid() { return account.loggedIn() ? account.uuid() : null; }
            @Override public String accessToken() { return account.loggedIn() ? account.accessToken() : null; }
            @Override public String name() { return account.loggedIn() ? account.name() : cfg.offlineName; }
        };
        this.auth = new SessionAuth(cfg::signalingHttp, () -> null, session);
        this.hooks = new HostHooks() {
            @Override public boolean relayOnlyNow() { return false; }   // 서버는 중계 강제를 못 한다(접속자가 스스로 고르는 중계는 받는다)
            @Override public void registerTunnelPort(int localPort, String realIp) { if (realIp != null && !realIp.isEmpty()) tunnelIps.put(localPort, realIp); }
            @Override public void unregisterTunnelPort(int localPort) { tunnelIps.remove(localPort); }
            @Override public void registerConnectionType(String realIp, boolean usesRelay) {}
            @Override public String onlinePlayerHashes(String roomId) { return ""; }
            @Override public String chatWindow(long fromMs, long toMs, String room) { return kfc.udp.core.hostlog.HostEventLog.chatWindowJson(fromMs, toMs); } // 신고 교차 확인 — 서버가 받은 채팅(프록시 뒤는 백엔드가 전달한 것)
            @Override public String authToken() { return auth.ensureToken(); }
            @Override public void authRejected() { auth.invalidate(); }
            @Override public String clientInfo() { return ServerCoreEnv.this.clientInfo(); }
            @Override public String roomInfo() { return ServerCoreEnv.this.roomInfo(); }
            @Override public String roomAcl() { return cfg.aclJson(); }
            @Override public void onSignaling(boolean up, String reason) {
                platform.log(up ? "INFO" : "WARN", up ? "시그널링 연결 복구" : "시그널링 연결 끊김: " + reason);
            }
            @Override public void onServerNotice(String notice) { platform.log("WARN", "시그널링 서버 안내: " + notice); }
        };
    }

    SessionAuth sessionAuth() { return auth; }

    ServerAccount account() { return account; }

    @Override public String modVersion() { return platform.modVersion(); }
    @Override public boolean acceptsNewerClients() { return platform.acceptsNewerClients(); }
    @Override public boolean acceptsOlderClients() { return platform.acceptsOlderClients(); }
    // 설정으로 버전 이름을 바꿨으면 프로토콜은 모른다
    @Override public int mcProtocol() { return cfg.mcVersion != null && !cfg.mcVersion.isBlank() ? 0 : platform.mcProtocol(); }
    @Override public String mcVersion() { return cfg.mcVersion != null && !cfg.mcVersion.isBlank() ? cfg.mcVersion : platform.mcVersion(); }
    @Override public String signalingUrl() { return cfg.signaling; }
    @Override public String signalingHttpUrl() { return cfg.signalingHttp(); }
    @Override public String stunUrl() { return cfg.stun; }
    @Override public String turnUrl() { return cfg.turn; }
    @Override public boolean relayOnly() { return false; }
    @Override public AuthProvider auth() { return auth; }
    /** 서버는 번역 파일이 없다 — 콘솔에 보일 영어 문구(시그널링이 거절한 사유 등). 모르는 키는 키 그대로. */
    private static final java.util.Map<String, String> EN = java.util.Map.ofEntries(
            java.util.Map.entry("err.reject.java-old", "This Java is outdated (security fix missing, CVE-2026-91403/114938) - update Java and restart the server"),
            java.util.Map.entry("err.reject.banned", "This account is banned from instant-p2p"),
            java.util.Map.entry("err.reject.no-host-perm", "This account may not host rooms"),
            java.util.Map.entry("err.reject.no-public", "This account may not open public rooms (invite-code rooms are fine)"),
            java.util.Map.entry("err.reject.host-blocked", "This room host is blocked"),
            java.util.Map.entry("err.reject.net-full", "The network is full right now - try again later"),
            java.util.Map.entry("err.reject.too-many-rooms", "Too many rooms for this account"),
            java.util.Map.entry("err.reject.too-old", "This mod version is too old - update instant-p2p"),
            java.util.Map.entry("err.reject.unofficial", "This build is not an official instant-p2p build"),
            java.util.Map.entry("err.reject.cooldown", "Please wait before opening a room again"),
            java.util.Map.entry("err.reject.need-consent-host", "The operator account has not accepted the terms of use yet"),
            java.util.Map.entry("err.reject.need-consent-join", "The terms of use have not been accepted yet"),
            java.util.Map.entry("err.reject.discord-required", "Discord verification is required"),
            java.util.Map.entry("err.refused", "The signaling server refused the connection"),
            java.util.Map.entry("err.reject.until", "(until %s)"));
    @Override public String t(String key) { return EN.getOrDefault(key, key); }
    @Override public HostHooks hostHooks() { return hooks; }

    @Override public String clientInfo() {
        return "v=" + enc(platform.modVersion())
                + "&mc=" + enc(platform.mcVersion())
                + "&j=" + enc(Runtime.version().toString())
                + "&jf=" + (kfc.udp.core.JreFix.isFixed() ? 1 : 0); // 이 Java 가 보안 수정을 갖췄는지(클라이언트 모드와 같은 판정) — 1 이면 서버는 j= 버전 번호 표를 보지 않는다
    }

    @Override public PublicRoomEnv publicRoom() {
        return new PublicRoomEnv() {
            @Override public String announcedChannel() { return cfg.announcedChannel(); }
            @Override public boolean channelAnd() { return cfg.channelAnd; }
            // 서버의 밴 목록(banned-players.json)을 해시로 — 밴당한 사람의 방 목록에서 이 방이 빠지고, 운영 화면(hostbans)에 누가 누구를 밴했는지 뜬다
            @Override public String bannedPlayerHashes(String roomCode) {
                return kfc.udp.core.moderation.BanHash.encode(roomCode, ServerBans.uuids(java.nio.file.Path.of("banned-players.json"), java.time.OffsetDateTime.now()));
            }
        };
    }

    /** 방 정보 JSON — 서버의 호스트 로그가 이 값으로 방 구간을 연다(공개 방 조건: signed 등). */
    String roomInfo() {
        JsonObject o = new JsonObject();
        o.addProperty("public", cfg.publicRoom);
        o.addProperty("title", cfg.publicRoom ? cfg.title : "");
        o.addProperty("max", cfg.maxPlayers > 0 ? cfg.maxPlayers : platform.maxPlayers());
        JsonObject opts = new JsonObject();
        opts.addProperty("cheats", false);
        opts.addProperty("broadcast", cfg.allowBroadcast);
        opts.addProperty("relay_forced", false);
        opts.addProperty("signed", platform.signedChatEnforced());
        o.add("opts", opts);
        return o.toString();
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
