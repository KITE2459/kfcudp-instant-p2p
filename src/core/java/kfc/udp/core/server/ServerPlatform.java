package kfc.udp.core.server;

import java.nio.file.Path;

/** 서버 어댑터(Fabric 서버·Velocity·하니스)가 코어에 알려 주는 것 — 마인크래프트를 아는 쪽만 구현한다. */
public interface ServerPlatform {

    /** 어댑터 이름("fabric-server", "velocity", …) — 로그용. */
    String name();

    String modVersion();

    String mcVersion();

    /** ViaVersion 플러그인·모드가 있는지({@code CoreEnv.acceptsNewerClients}). 프록시는 이미 가장 새 버전을 알리므로 기본값 그대로 둔다. */
    default boolean acceptsNewerClients() { return false; }
    default boolean acceptsOlderClients() { return false; }
    default int mcProtocol() { return 0; }

    /** 설정 파일을 두는 폴더(config/instant-p2p 같은 곳). */
    Path configDir();

    /** 터널이 이어 줄 "host:port" — 설정의 target 이 비어 있을 때 쓴다(서버가 듣는 포트). */
    String defaultTarget();

    /** 지금 접속 중인 사람 수. */
    int onlinePlayers();

    /** 서버 정원. */
    int maxPlayers();

    /** 코어가 사용자에게 알릴 메시지(콘솔/로그). */
    void log(String level, String message);

    /**
     * 터널로 들어온 접속자의 <b>로컬 출발 포트</b>(마인크래프트 서버가 보는 127.0.0.1:포트 의 포트) — 이름은 대소문자 무시. 코어가 이 포트로 실제 IP 를
     * 찾아 IP 밴에 쓴다(IP 는 어댑터에 돌려주지 않는다). 모르면 null.
     */
    default Integer playerLocalPort(String name) { return null; }

    /** 프록시(Velocity) 뒤에서 도는가 — 설정의 role 이 auto 일 때 이걸로 정한다. 알아낼 수 없으면 false(설정으로 backend 를 고른다). */
    default boolean behindProxy() { return false; }

    /** 프록시 뒤 백엔드: 방장 기록 한 건(JSON)을 프록시로 보낸다. 지금 못 보내면 false(어댑터가 쌓아 두었다 보내도 된다). */
    default boolean sendToProxy(String eventJson) { return false; }

    /** 방 설정 JSON 의 opts — 서버가 공개 방 조건을 보는 값("signed" 등). 어댑터가 서버 설정에서 채운다. */
    default boolean signedChatEnforced() { return false; }
}
