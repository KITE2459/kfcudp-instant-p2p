package kfc.udp.core.game;

import java.util.UUID;

/** 지금 열린 방의 상태 — 모드의 다른 곳(방 설정·방장 신원)이 알려 주는 값. */
public interface RoomContext {
    boolean roomActive();

    /** 방장이 "입장 허용 확인"을 켰는가. */
    boolean approvalGate();

    UUID hostUuid();

    /** 방의 기본 게임 모드 이름(소문자: survival, creative …). */
    String activeGameMode();
}
