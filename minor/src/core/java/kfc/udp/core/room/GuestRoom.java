package kfc.udp.core.room;

import java.util.UUID;
import kfc.udp.core.config.P2PConfig;

/** 접속자 쪽이 방장에게 받아 둔 방 상태. */
public final class GuestRoom {

    /** 방 정원. 0이면 아직 못 받음(방장이거나 도착 전). */
    public static volatile int guestRoomMaxPlayers = 0;
    /** 방장 UUID — 인원 표시에서 방장은 특혜자여도 세기 위해. */
    public static volatile UUID guestHostUuid = null;
    /** 방장의 "방송 허용" 설정 — 방송인의 추방·강퇴 권한이 여기 달려 있어 화면이 실제와 맞게 보여 주려면 필요하다. */
    public static volatile boolean guestAllowBroadcast = false;
    /** 방장이 건 스트리머 채널(없으면 ""). */
    public static volatile String guestStreamerChannel = "";

    private GuestRoom() {}

    public static void applyGuestRoomState(int maxPlayers, UUID hostUuid, boolean allowBroadcast, String streamerChannel) {
        guestRoomMaxPlayers = maxPlayers;
        guestHostUuid = hostUuid;
        guestAllowBroadcast = allowBroadcast;
        guestStreamerChannel = streamerChannel == null ? "" : streamerChannel;
    }

    public static void reset() {
        applyGuestRoomState(0, null, false, "");
    }

    /** 지금 붙어 있는 방에 걸린 스트리머 채널 — 방장이면 내 설정, 접속자면 방장이 내려준 값. */
    public static String roomStreamerChannelHere() {
        return HostRoom.isRoomActive() ? P2PConfig.getStreamerChannel() : guestStreamerChannel;
    }

    /** 지금 붙어 있는 방이 "방송 허용" 방인가. 접속자 쪽 값은 화면 표시용이고, 실제 판정은 방장이 다시 한다. */
    public static boolean isBroadcastAllowedHere() {
        return HostRoom.isRoomActive() ? P2PConfig.isAllowBroadcast() : guestAllowBroadcast;
    }
}
