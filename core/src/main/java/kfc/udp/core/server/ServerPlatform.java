package kfc.udp.core.server;

import java.nio.file.Path;

/** 서버 어댑터(Fabric 서버·Velocity·하니스)가 코어에 알려 주는 것 — 마인크래프트를 아는 쪽만 구현한다. */
public interface ServerPlatform {

    /** 어댑터 이름("fabric-server", "velocity", …) — 로그용. */
    String name();

    String modVersion();

    String mcVersion();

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

    /** 방 설정 JSON 의 opts — 서버가 공개 방 조건을 보는 값("signed" 등). 어댑터가 서버 설정에서 채운다. */
    default boolean signedChatEnforced() { return false; }
}
