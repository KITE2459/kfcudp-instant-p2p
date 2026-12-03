package kfc.udp.core.room;

import com.google.gson.JsonObject;
import java.util.Random;
import kfc.udp.core.config.P2PConfig;

/** 지금 내가 열어 둔 방(방장 쪽)의 상태. 게임 객체는 갖지 않는다 — 게임 모드는 호출하는 쪽이 이름으로 넘긴다. */
public final class HostRoom {

    private static final Random RANDOM = new Random();
    /** 헷갈리는 글자(0/O, 1/I)를 뺀 초대 코드 글자. */
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public static final int MIN_PLAYERS = 2, MAX_PLAYERS = 100;

    /** 정원 입력 — 범위 안의 수가 아니면 -1. */
    public static int parseMaxPlayers(String text) {
        String t = text.trim();
        int v = t.matches("\\d{1,3}") ? Integer.parseInt(t) : -1;
        return v >= MIN_PLAYERS && v <= MAX_PLAYERS ? v : -1;
    }

    public static String activeInviteCode = null;
    public static int activeMaxPlayers = 8;
    /**
     * 지금 접속해 있는 게스트 수(방장 제외). 등급과 무관하게 전부 센다(정원 게이트·ESC 표기와 같게). 서버의 플레이어 목록을 그때그때 읽지 않는 이유:
     * DISCONNECT 이벤트와 목록 제거의 순서가 버전마다 다르고, GUI 스레드에서 서버 목록을 읽는 것은 안전하지 않다.
     */
    public static volatile int activeGuestCount = 0;
    public static boolean activeAllowCheats = false;
    public static boolean activePublicRoom = false;
    public static String activeTitle = "";
    /** 마지막으로 공지에 실린 채널 — 채널만 바뀌어도 다시 공지해야 하는지 본다. */
    public static String activeChannel = "";

    private HostRoom() {}

    /**
     * 서버 스레드가 센 지금 게임 안 인원(방장 포함) — 공개 방이면 목록에 알린다. 접속·퇴장 때마다 실제 플레이어 목록을 다시 세므로 한 번 어긋나도 이어지지 않는다
     * (서버 어댑터와 같은 방식, P2PBanManager.syncPlayerCount).
     */
    public static void setPlayerCount(int total) {
        activeGuestCount = Math.max(0, total - 1);
        if (activePublicRoom) kfc.udp.core.quic.QuicBridge.updatePublicRoomPlayerCount(total, activeMaxPlayers);
    }

    public static boolean isRoomActive() { return activeInviteCode != null; }

    /** 내가 열어 둔 방 코드(없으면 null) — 방 목록이 내 방은 숨기지 않게 쓴다. */
    public static String activeRoomCode() { return activeInviteCode; }

    public static int getActiveMaxPlayers() { return activeMaxPlayers; }
    public static boolean isActiveAllowCheats() { return activeAllowCheats; }
    public static boolean isActivePublicRoom() { return activePublicRoom; }
    public static String getActiveTitle() { return activeTitle; }

    public static String generateCode() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        return sb.toString();
    }

    /** 공개 방인데 제목이 비었으면 방장 이름으로 짓는다. */
    public static String titleOrDefault(boolean publicRoom, String title, String hostName) {
        return publicRoom && title.isEmpty() ? "Room - " + hostName : title;
    }

    /** 설정 화면의 값이 지금 방(과 저장된 설정)과 다른가 — 게임 모드·제목은 화면이 따로 비교한다. */
    public static boolean settingsDiffer(int maxPlayers, boolean allowCheats, boolean publicRoom, boolean relayOnly, boolean allowBroadcast,
            boolean approvalGate, boolean discordOnly) {
        return maxPlayers != activeMaxPlayers || allowCheats != activeAllowCheats || publicRoom != activePublicRoom
                || relayOnly != P2PConfig.isRelayOnly() || allowBroadcast != P2PConfig.isAllowBroadcast()
                || approvalGate != P2PConfig.isApprovalGate() || discordOnly != P2PConfig.isDiscordOnly();
    }

    /** 새 설정이면 공개 방 공지를 다시 해야(또는 내려야) 하는가. */
    public static boolean announceChanged(boolean publicRoom, String title, int maxPlayers, String channel, boolean broadcastChanged, int oldMaxPlayers) {
        return publicRoom != activePublicRoom
                || publicRoom && (!title.equals(activeTitle) || maxPlayers != oldMaxPlayers || !channel.equals(activeChannel) || broadcastChanged);
    }

    /** 서버의 호스트 로그에 보낼 방 설정(JSON). 방이 안 열려 있으면 "". 제목은 공개 방일 때만 싣는다. */
    public static String infoJson(String gameMode, boolean signedChat) {
        if (activeInviteCode == null) return "";
        JsonObject o = new JsonObject();
        o.addProperty("public", activePublicRoom);
        o.addProperty("title", activePublicRoom && activeTitle != null ? activeTitle : "");
        o.addProperty("max", activeMaxPlayers);
        JsonObject opts = new JsonObject();
        if (gameMode != null) opts.addProperty("mode", gameMode);
        opts.addProperty("cheats", activeAllowCheats);
        opts.addProperty("broadcast", P2PConfig.isAllowBroadcast());
        opts.addProperty("relay_forced", P2PConfig.isRelayOnly());
        opts.addProperty("signed", signedChat); // 서버가 이 값이 거짓인 방을 공개 목록에서 뺀다
        o.add("opts", opts);
        return o.toString();
    }

    /** 방을 닫은 뒤 옵션을 기본값으로(중계 통신 강제는 전역 설정이라 그대로). */
    public static void resetOptions() {
        activeMaxPlayers = 8;
        activeAllowCheats = false;
        activePublicRoom = false;
        activeTitle = null;
        activeChannel = "";
    }
}
