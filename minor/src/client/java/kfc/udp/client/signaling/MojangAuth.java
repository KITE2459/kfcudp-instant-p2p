package kfc.udp.client.signaling;

import kfc.udp.core.auth.McSession;
import kfc.udp.core.auth.SessionAuth;
import kfc.udp.client.util.P2PConfig;


import java.util.UUID;

/**
 * 공개 방을 올리기 위한 모장 계정 확인.
 * <p>
 * 진짜 마인크래프트 서버가 쓰는 흐름 그대로다:
 * <ol>
 *   <li>서버에서 난수 challenge 를 받는다.</li>
 *   <li>{@code joinServer(uuid, accessToken, challenge)} 로 <b>모장에</b> 그 challenge 를 등록한다.</li>
 *   <li>서버에 닉네임 + challenge 를 보내면, 서버가 모장의 {@code hasJoined} 로 직접 확인하고
 *       내 UUID 에 묶인 게시 토큰을 내려준다.</li>
 * </ol>
 * 그 토큰을 공개 방 공지 연결의 쿼리 파라미터로 실어 보낸다({@link PublicRoomAnnouncer}) —
 * 방은 로비의 peer 존재로 만들어지므로 연결 시점에 막아야 하고, 그래서 메시지 형식은 안 건드린다.
 * <p>
 * <b>증명이 모드가 아니라 모장에서 온다</b>는 게 핵심이다. 모드를 고쳐 이 과정을 건너뛰면 토큰이
 * 없어 게시가 거부되고, 프로토콜을 뜯어 봇을 만들려면 실제 계정이 필요해 UUID 로 영구 밴할 수 있다.
 * <p>
 * 오프라인(크랙) 계정은 인증이 불가능하므로 <b>공개 방·중계를 쓸 수 없다</b> — 서버의 정품 인증 예외
 * 목록({@code offline-hosts.json})에 닉네임이 있을 때만 예외다(운영자 혼자 하는 실 테스트용). 그 스위치를
 * 클라이언트에 두면 그게 곧 우회 수단이 되므로 서버 쪽에만 있다.
 */
public final class MojangAuth {

    /** 플레이어의 게임 세션 — 계정 확인 흐름 자체는 코어({@link SessionAuth})로 옮겼고, 여기엔 마크 버전마다 갈리는 세션 접근만 남는다. */
    private static final McSession SESSION = new McSession() {
        @Override public UUID uuid() { return sessionUuid(); }
        @Override public String accessToken() { return sessionAccessToken(); }
        @Override public String name() { return sessionName(); }
        @Override public void joinServer(UUID id, String accessToken, String serverId) throws Exception {
            MojangAuth.joinServer(id, accessToken, serverId);
        }
    };

    private static final SessionAuth AUTH = new SessionAuth(
            () -> P2PConfig.SIGNALING_HTTP_URL,
            () -> P2PConfig.TURN_USERNAME != null && P2PConfig.TURN_CREDENTIAL != null
                    ? new String[]{P2PConfig.TURN_USERNAME, P2PConfig.TURN_CREDENTIAL} : null,
            SESSION);

    private MojangAuth() {}

    /** 지금 쓸 수 있는 토큰, 없으면 null. */
    public static String tokenOrNull() { return AUTH.tokenOrNull(); }

    public static String lastError() { return AUTH.lastError(); }

    /** 서버가 이 토큰을 거절했다(401) — 버려서 다음 {@link #ensureToken}이 새로 받게 한다. */
    public static void invalidate() { AUTH.invalidate(); }

    /** 중계(TURN) 계정 — 블로킹, 못 받으면 null. */
    public static String[] turnCredentials() { return AUTH.turnCredentials(); }

    /** 방 목록·방 열기 화면에서 미리 받아 둔다 — 실제 접속 때 기다리지 않게. */
    public static void prefetchTurnAsync() { AUTH.prefetchTurnAsync(); }

    /** 시그널링 WS 주소에 게시 토큰을 붙인다 — 토큰이 없으면 주소를 그대로 준다. */
    public static String withToken(String url) { return AUTH.withToken(url); }

    /** 토큰을 확보한다(블로킹). 실패하면 null({@link #lastError}에 이유). */
    public static String ensureToken() { return AUTH.ensureToken(); }

    /** 지금 로그인한 계정의 UUID(없으면 null) — 동의 기록을 계정별로 구분하는 데 쓴다. */
    public static String currentUuidOrNull() {
        try {
            UUID u = sessionUuid();
            return u == null ? null : u.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    // ── 버전별로 갈리는 것만 아래로 모은다 ──────────────────────────────────

    //? if >=26.1 {
    /*private static UUID sessionUuid() {
        return net.minecraft.client.Minecraft.getInstance().getUser().getProfileId();
    }

    private static String sessionAccessToken() {
        return net.minecraft.client.Minecraft.getInstance().getUser().getAccessToken();
    }

    private static String sessionName() {
        return net.minecraft.client.Minecraft.getInstance().getUser().getName();
    }

    private static void joinServer(UUID id, String accessToken, String challenge) throws Exception {
        net.minecraft.client.Minecraft.getInstance().services().sessionService()
                .joinServer(id, accessToken, challenge);
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*private static UUID sessionUuid() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
    }

    private static String sessionAccessToken() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getAccessToken();
    }

    private static String sessionName() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername();
    }

    // getSessionService()가 1.21.9에서 getApiServices().sessionService()로 옮겨갔다
    // (BlockedPlayersScreen.fetchProfileAsync 와 같은 경계).
    private static void joinServer(UUID id, String accessToken, String challenge) throws Exception {
        net.minecraft.client.MinecraftClient.getInstance().getApiServices().sessionService()
                .joinServer(id, accessToken, challenge);
    }
    *///?}
    //? if <1.21.9 {
    private static UUID sessionUuid() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
    }

    private static String sessionAccessToken() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getAccessToken();
    }

    private static String sessionName() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername();
    }

    private static void joinServer(UUID id, String accessToken, String challenge) throws Exception {
        net.minecraft.client.MinecraftClient.getInstance().getSessionService()
                .joinServer(id, accessToken, challenge);
    }
    //?}
}
