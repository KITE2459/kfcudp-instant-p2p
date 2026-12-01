package kfc.udp.core;

/** 공개 방 공지(PublicRoomAnnouncer)가 호스트 쪽 설정에서 읽는 값 — 클라이언트는 GUI 설정, 서버는 설정 파일에서 온다. */
public interface PublicRoomEnv {

    /** 방이 공지할 채널(태그) 문자열 — 방 목록 필터와 맞는 사람에게만 보인다. */
    String announcedChannel();

    /** 태그 조건이 AND 인지(아니면 OR). */
    boolean channelAnd();

    /** 이 방에서 차단한 플레이어의 해시 목록 — 시그널링에 공지할 때 함께 보낸다(원문은 안 나간다). 없으면 빈 문자열. */
    String bannedPlayerHashes(String roomCode);
}
