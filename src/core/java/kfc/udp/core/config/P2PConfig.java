package kfc.udp.core.config;
import kfc.udp.core.moderation.BanList;

import kfc.udp.core.room.PublicRoomAnnouncer;
import kfc.udp.core.signaling.WebSocketClient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * P2P 인프라 접속 설정 (시그널링/STUN/TURN) — 호스트·조인 공용.
 * <p>
 * 서버 배치가 바뀌면 이 파일만 고치면 된다. 빌드 없이 JVM 프로퍼티로도 재정의 가능:
 * <pre>
 *   -Dkfcudp.signaling=wss://HOST   (로컬 테스트 서버면 ws://HOST:PORT)
 *   -Dkfcudp.stun=stun:HOST:PORT
 *   -Dkfcudp.turn=turn:HOST:PORT
 *   -Dkfcudp.turn.user=USER  -Dkfcudp.turn.pass=PASS
 * </pre>
 */
public final class P2PConfig {

    /**
     * 지금 실행 중인 마인크래프트 버전 문자열(예: "1.21.5", "26.2") — 공개 방 목록을
     * 서로 접속 자체가 안 되는 버전끼리 자동으로 분리하는 데 쓴다(PublicRoomAnnouncer/
     * PublicRoomBrowser 참고). Fabric Loader API로 구하므로 Yarn/Mojang 매핑 어느
     * 쪽으로 빌드해도 동일하게 동작 — 버전별 분기가 필요 없다. 채널(사용자가 직접
     * 고르는 값)과는 완전히 별개 축이라, 채널이 같아도 버전이 다르면 목록에 안
     * 뜬다(반대도 마찬가지) — 애초에 접속이 안 되는 상대를 목록에 보여줄 이유가
     * 없어서 사용자 입력 없이 항상 강제 적용한다.
     */
    public static volatile String MC_VERSION = "unknown";

    /** 지금 실행 중인 모드(instant-p2p) 버전 문자열(예: "1.2.1", stonecutter.properties.toml의
     * mod.version) — MC_VERSION만으로는 같은 마인크래프트 버전에서 모드 버전이 다른(=프로토콜이
     * 다를 수 있는) 방끼리도 서로 보였다. 마인크래프트 버전과 별개로 이것도 정확히 같아야만
     * 접속 가능한 방으로 친다(RoomEntry.sameVersion) — 패치 하나 차이라도 다르면 회색 처리.
     */
    public static volatile String MOD_VERSION = "unknown";

    /** 플랫폼(Fabric·NeoForge)이 시작할 때 한 번 — 마인크래프트·모드 버전을 넣어 준다(코어는 로더 API 를 모른다). */
    /** 내 마인크래프트 프로토콜 번호(모르면 0 — 그러면 버전 이름으로 비교한다). */
    public static volatile int MC_PROTOCOL;

    public static void initVersions(String mc, String mod) {
        MC_VERSION = mc;
        MOD_VERSION = mod;
    }

    /**
     * 이 빌드가 기본으로 붙는 시그널링. {@code -Dkfcudp.signaling=wss://HOST} 로 다른 서버에 붙을 수 있다(이 값이 항상 우선한다).
     */
    private static final String DEFAULT_SIGNALING = "wss://kite-private-cloud.kro.kr";

    /**
     * 시그널링 주소 — <b>TLS(wss)</b>.
     * <p>
     * 평문(ws://)이면 인증서 지문·후보(공인 IP)·모장 토큰이 그대로 보여서, 통신 경로 중간에서
     * 지문을 바꿔치기하면 QUIC 터널의 지문 대조가 무력해진다. {@link WebSocketClient} 는 wss 일 때
     * 인증서의 도메인까지 확인한다.
     */
    public static final String SIGNALING_URL =
            System.getProperty("kfcudp.signaling", DEFAULT_SIGNALING);

    /** SIGNALING_URL의 HTTP 버전 — mc-signaling의 REST API(/api/v1/roles 등, WS 업그레이드가
     * 아닌 일반 GET)를 부를 때 쓴다. ws→http, wss→https만 바꾸고 호스트:포트는 그대로다(같은
     * 서버가 같은 포트에서 WS 업그레이드와 일반 HTTP 요청을 같이 받는다). */
    public static final String SIGNALING_HTTP_URL =
            SIGNALING_URL.startsWith("wss://") ? "https://" + SIGNALING_URL.substring(6)
                    : SIGNALING_URL.startsWith("ws://") ? "http://" + SIGNALING_URL.substring(5)
                    : SIGNALING_URL;

    /** 이 빌드의 기본 시그널링(운영)에 붙어 있는지 — 아니면 -Dkfcudp.signaling 으로 테스트·로컬 서버에 붙은 것이다(서버별 기록을 나눌 때 쓴다). */
    public static boolean isDefaultSignaling() {
        return SIGNALING_URL.equals(DEFAULT_SIGNALING);
    }

    /**
     * STUN 주소(임시 계정 방식의 TURN 서버와 같은 곳).
     */
    public static final String STUN_URL =
            System.getProperty("kfcudp.stun", "stun:kite-private-cloud.kro.kr:3490");

    /** 위와 같은 서버. UDP 가 막힌 망이면 같은 포트의 TCP 로 잡는다(TurnAllocation). */
    public static final String TURN_URL =
            System.getProperty("kfcudp.turn", "turn:kite-private-cloud.kro.kr:3490");

    /**
     * TURN 계정 — <b>기본값이 없다</b>. 계정은 모장 인증을 거쳐 시그널링에서 받는다
     * ({@code MojangAuth.turnCredentials}). 예전엔 고정 계정이 jar 에 박혀 있어서, jar 를 열어 본
     * 누구나 이 서버의 coturn 을 UDP 프록시로 쓸 수 있었다. 이 두 값은 테스트용 덮어쓰기일 뿐이다.
     */
    public static final String TURN_USERNAME = System.getProperty("kfcudp.turn.user");
    public static final String TURN_CREDENTIAL = System.getProperty("kfcudp.turn.pass");

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_DIR     = Path.of("config", "instant-p2p");
    private static final Path SETTINGS_FILE  = CONFIG_DIR.resolve("settings.json");
    /** 이번에 켜기 전부터 settings.json 이 있었는지 — 처음 깔 사람과 올라온 사람을 가른다(달라진 점 화면). 다른 설정이 파일을 만들기 전에 잰다. */
    private static final boolean HAD_SETTINGS = Files.exists(SETTINGS_FILE);

    /**
     * 방 설정 파일 — 서버 어댑터도 같은 모양의 파일을 읽는다({@code ServerConfig}), 그대로 복사해 쓸 수 있게 방에 관한 값만 둔다.
     * 1.8 까지는 settings.json 에 있던 값이라 파일이 없으면 옮겨 온다(옛 값은 되돌아갈 때를 위해 남긴다).
     */
    private static final Path ROOM_FILE = CONFIG_DIR.resolve("room.json");
    static { migrateRoomFile(); }

    private static void migrateRoomFile() {
        JsonObject old = readSettingsFile();
        if (old == null || Files.exists(ROOM_FILE)) return;
        updateRoomFile(room -> {
            for (String key : new String[] {"channels", "channelAnd", "streamerChannel", "allowBroadcast", "discordOnly", "approvalGate"}) {
                if (old.has(key)) room.add(key, old.get(key));
            }
        });
    }

    /** 마지막으로 연 방의 값 — 방 만들기 마법사의 처음 값. */
    public record LastRoom(boolean publicRoom, String title, int maxPlayers, String gameMode, boolean allowCheats) { }

    public static LastRoom lastRoom() {
        JsonObject o = readRoomFile();
        LastRoom d = new LastRoom(false, "", 8, "adventure", false);
        if (o == null) return d;
        try {
            return new LastRoom(o.has("publicRoom") && o.get("publicRoom").getAsBoolean(),
                    o.has("title") ? o.get("title").getAsString() : d.title(),
                    o.has("maxPlayers") ? o.get("maxPlayers").getAsInt() : d.maxPlayers(),
                    o.has("gameMode") ? o.get("gameMode").getAsString() : d.gameMode(),
                    o.has("allowCheats") && o.get("allowCheats").getAsBoolean());
        } catch (RuntimeException e) {
            return d; // 손으로 고치다 틀린 값
        }
    }

    /** 방을 열거나 설정을 적용할 때. 초대 코드 방이면 앞서 쓴 공개 방 제목을 남긴다. */
    public static void setLastRoom(LastRoom r) {
        updateRoomFile(o -> {
            o.addProperty("publicRoom", r.publicRoom());
            if (r.publicRoom()) o.addProperty("title", r.title());
            o.addProperty("maxPlayers", r.maxPlayers());
            o.addProperty("gameMode", r.gameMode());
            o.addProperty("allowCheats", r.allowCheats());
        });
    }

    /**
     * <b>TURN 전용(relay-only) 스위치.</b>
     * <p>
     * true 면 ICE 후보를 relay 만 수집한다(=직결/홀펀칭 없음, 100% TURN 경유,
     * 상대에게 내 실제 IP가 노출되지 않는다). 기본값 false, 설정 파일에 저장돼
     * 세션을 넘어 유지된다. Custom Room(호스팅)과 Join Room/방 목록(접속) 화면의
     * "중계 통신 강제" 체크박스가 전부 이 하나의 값을 그대로 읽고 쓴다 —
     * 호스트는 강제인데 접속자는 아니게(또는 그 반대로) 어긋나는 걸 막기 위해
     * 화면마다 따로 상태를 들고 있지 않는다.
     */
    private static volatile boolean relayOnly = loadRelayOnly();

    public static boolean isRelayOnly() {
        return relayOnly;
    }

    public static void setRelayOnly(boolean value) {
        if (relayOnly == value) return;
        relayOnly = value;
        updateSettingsFile(o -> o.addProperty("relayOnly", value));
    }

    /** 방송인 권한이 확인돼 중계 통신 강제를 자동으로 한 번 처리했는지(StreamerRelay) — 한 번 처리하면 사용자가 나중에 꺼도 다시 켜지 않는다. */
    private static volatile boolean streamerRelayDone = loadStreamerRelayDone();

    public static boolean isStreamerRelayDone() {
        return streamerRelayDone;
    }

    public static void setStreamerRelayDone(boolean value) {
        if (streamerRelayDone == value) return;
        streamerRelayDone = value;
        updateSettingsFile(o -> o.addProperty("streamerRelayDone", value));
    }

    public static boolean hadSettingsBefore() {
        return HAD_SETTINGS;
    }

    /** 마지막으로 켜 본 모드 버전(ReleaseNotesScreen 의 "달라진 점"). 없으면 빈 문자열. */
    public static String lastSeenVersion() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("lastSeenVersion") && o.get("lastSeenVersion").isJsonPrimitive() ? o.get("lastSeenVersion").getAsString() : "";
    }

    public static void setLastSeenVersion(String version) {
        updateSettingsFile(o -> o.addProperty("lastSeenVersion", version));
    }

    private static boolean loadStreamerRelayDone() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("streamerRelayDone") && o.get("streamerRelayDone").getAsBoolean();
    }

    /**
     * 중계 통신 강제 안내 팝업(RelayNoticeScreen)에서 "다시 보지 않기"를 누른 마크 계정 UUID 목록 — 계정별로 따로 둔다(같은 PC 의 다른 계정에는 다시 뜬다).
     * 이 PC 의 settings.json 에만 남고 서버로 보내지 않는다.
     */
    private static final java.util.Set<String> relayNoticeHidden = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static { relayNoticeHidden.addAll(loadRelayNoticeHidden()); }

    public static boolean isRelayNoticeHidden(String uuid) {
        return relayNoticeHidden.contains(uuid);
    }

    public static void hideRelayNotice(String uuid) {
        if (!relayNoticeHidden.add(uuid)) return;
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        relayNoticeHidden.stream().sorted().forEach(arr::add);
        updateSettingsFile(o -> o.add("relayNoticeHidden", arr));
    }

    private static java.util.List<String> loadRelayNoticeHidden() {
        JsonObject o = readSettingsFile();
        if (o == null || !o.has("relayNoticeHidden") || !o.get("relayNoticeHidden").isJsonArray()) return java.util.List.of();
        java.util.List<String> out = new java.util.ArrayList<>();
        for (com.google.gson.JsonElement e : o.getAsJsonArray("relayNoticeHidden")) {
            if (e.isJsonPrimitive()) out.add(e.getAsString());
        }
        return out;
    }

    private static boolean loadRelayOnly() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("relayOnly") && o.get("relayOnly").getAsBoolean();
    }

    /** 방송 비허용 방에 접속하려 할 때 뜨는 확인 팝업의 "다시 보지 않기" — 기본은 매번 뜬다. */
    private static volatile boolean broadcastJoinWarningDismissed = loadBroadcastJoinWarningDismissed();

    public static boolean isBroadcastJoinWarningDismissed() {
        return broadcastJoinWarningDismissed;
    }

    public static void setBroadcastJoinWarningDismissed(boolean value) {
        if (broadcastJoinWarningDismissed == value) return;
        broadcastJoinWarningDismissed = value;
        updateSettingsFile(o -> o.addProperty("broadcastJoinWarningDismissed", value));
    }

    private static boolean loadBroadcastJoinWarningDismissed() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("broadcastJoinWarningDismissed") && o.get("broadcastJoinWarningDismissed").getAsBoolean();
    }

    /** 방송 허용을 켠 채로 방을 열 때 뜨는 "스트리머 보호 기능 활성화" 안내 팝업의 "다시 보지 않기"
     * — 기본은 매번 뜬다. 다른 경고 dismissed 값들과 완전히 독립적이다. */
    private static volatile boolean streamerProtectionWarningDismissed = loadStreamerProtectionWarningDismissed();

    public static boolean isStreamerProtectionWarningDismissed() {
        return streamerProtectionWarningDismissed;
    }

    public static void setStreamerProtectionWarningDismissed(boolean value) {
        if (streamerProtectionWarningDismissed == value) return;
        streamerProtectionWarningDismissed = value;
        updateSettingsFile(o -> o.addProperty("streamerProtectionWarningDismissed", value));
    }

    private static boolean loadStreamerProtectionWarningDismissed() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("streamerProtectionWarningDismissed") && o.get("streamerProtectionWarningDismissed").getAsBoolean();
    }

    /** 정원이 찬 방에 개발자·서포터 특권으로 밀고 들어갈 때 뜨는 확인 팝업의 "다시 보지 않기" —
     * 기본은 매번 뜬다. 개발자·서포터도 이제 정원에 그대로 세이므로(countedPlayers), 특권은
     * "정원이 차도 들어갈 수 있다"는 뜻이 됐다 — 조용히 들어가는 대신 한 번은 스스로 확인하게 한다. */
    private static volatile boolean capacityBypassWarningDismissed = loadCapacityBypassWarningDismissed();

    public static boolean isCapacityBypassWarningDismissed() {
        return capacityBypassWarningDismissed;
    }

    public static void setCapacityBypassWarningDismissed(boolean value) {
        if (capacityBypassWarningDismissed == value) return;
        capacityBypassWarningDismissed = value;
        updateSettingsFile(o -> o.addProperty("capacityBypassWarningDismissed", value));
    }

    private static boolean loadCapacityBypassWarningDismissed() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("capacityBypassWarningDismissed") && o.get("capacityBypassWarningDismissed").getAsBoolean();
    }

    /** 치지직 연동 조회(link/status) 인증용 — 이 설치본이 한 번 만들어서 계속 재사용하는 무작위
     * 값. mc-signaling이 link/start 때 같이 받아 그 연동(ChzzkLink)에 저장해두고, 나중에
     * link/status에서 똑같은 값을 요구한다 — 아니면 남의 UUID로 아무나 "이 사람이 어떤 치지직
     * 채널과 연동됐는지" 조회할 수 있었다(mc-signaling chzzk.go의 ChzzkLink 주석 참고). 처음
     * 쓰일 때 없으면 그때 만들어서 저장한다(굳이 모드 설치 시점에 미리 만들 필요 없음). */
    private static volatile String chzzkViewToken;

    public static synchronized String getOrCreateChzzkViewToken() {
        if (chzzkViewToken != null) return chzzkViewToken;
        JsonObject o = readSettingsFile();
        String loaded = o != null && o.has("chzzkViewToken") ? o.get("chzzkViewToken").getAsString() : null;
        chzzkViewToken = loaded != null && !loaded.isEmpty() ? loaded : java.util.UUID.randomUUID().toString();
        if (!chzzkViewToken.equals(loaded)) updateSettingsFile(obj -> obj.addProperty("chzzkViewToken", chzzkViewToken));
        return chzzkViewToken;
    }

    /** 타이틀에서 [멀티플레이]를 눌렀을 때 바닐라 서버 목록부터 보여줄지 — 기본은 커스텀 방(방 목록)부터. */
    private static volatile boolean serverListFirst = loadServerListFirst();

    public static boolean isServerListFirst() {
        return serverListFirst;
    }

    public static void setServerListFirst(boolean value) {
        if (serverListFirst == value) return;
        serverListFirst = value;
        updateSettingsFile(o -> o.addProperty("serverListFirst", value));
    }

    private static boolean loadServerListFirst() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("serverListFirst") && o.get("serverListFirst").getAsBoolean();
    }

    /** 방 목록에서 내 마인크래프트 버전과 다른 방을 숨길지 — 기본은 보여준다(회색으로). */
    private static volatile boolean hideOtherVersions = loadHideOtherVersions();

    public static boolean isHideOtherVersions() {
        return hideOtherVersions;
    }

    public static void setHideOtherVersions(boolean value) {
        if (hideOtherVersions == value) return;
        hideOtherVersions = value;
        updateSettingsFile(o -> o.addProperty("hideOtherVersions", value));
    }

    private static boolean loadHideOtherVersions() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("hideOtherVersions") && o.get("hideOtherVersions").getAsBoolean();
    }

    /**
     * <b>방송(인터넷 스트리밍) 노출 허용.</b>
     * <p>
     * 새 신호 필드 없이 채널 시스템을 그대로 재사용한다 — 이 값이 켜져 있으면 공지되는 채널 문자열에
     * {@link #BROADCAST_TAG}가 하나 더 붙을 뿐이고(PublicRoomAnnouncer.sendUpdate 참고), 실제 접속 lobby
     * (getEffectiveChannels)는 안 건드린다 — 즉 이 방을 원래 볼 수 있는 사람에게만(채널이 겹치는 사람)
     * "방송 허용" 여부가 추가로 드러날 뿐, 못 보던 사람이 새로 보이게 되는 건 아니다. 기본값은 꺼짐
     * (노출에 동의하는 사람만 켠다).
     */
    /**
     * 새 접속자는 관전으로 시작하고 방장이 허용하면 입장한다(AdmitGate) — 방장이 켜는 방 설정. 설정 파일에 저장돼 세션을 넘어 유지된다. 기본 꺼짐.
     */
    private static volatile boolean approvalGate = loadApprovalGate();

    public static boolean isApprovalGate() {
        return approvalGate;
    }

    public static void setApprovalGate(boolean value) {
        if (approvalGate == value) return;
        approvalGate = value;
        updateRoomFile(o -> o.addProperty("approvalGate", value));
    }

    private static boolean loadApprovalGate() {
        JsonObject o = readRoomFile();
        return o != null && o.has("approvalGate") && o.get("approvalGate").getAsBoolean();
    }

    /** 디스코드 인증자만 입장 — 공개 방·초대 코드 방 모두. 방장이 서버에 보내는 acl(BanList.aclJson)의 discordOnly 로 실리고,
     * 미인증 접속자는 서버가 후보를 보여 주기 전에 discord-required 로 거절한다. */
    private static volatile boolean discordOnly = loadDiscordOnly();

    public static boolean isDiscordOnly() {
        return discordOnly;
    }

    public static void setDiscordOnly(boolean value) {
        if (discordOnly == value) return;
        discordOnly = value;
        updateRoomFile(o -> o.addProperty("discordOnly", value));
    }

    private static boolean loadDiscordOnly() {
        JsonObject o = readRoomFile();
        return o != null && o.has("discordOnly") && o.get("discordOnly").getAsBoolean();
    }

    private static volatile boolean allowBroadcast = loadAllowBroadcast();

    public static boolean isAllowBroadcast() {
        return allowBroadcast;
    }

    public static void setAllowBroadcast(boolean value) {
        if (allowBroadcast == value) return;
        allowBroadcast = value;
        updateRoomFile(o -> o.addProperty("allowBroadcast", value));
    }

    private static boolean loadAllowBroadcast() {
        JsonObject o = readRoomFile();
        return o != null && o.has("allowBroadcast") && o.get("allowBroadcast").getAsBoolean();
    }

    /** 방 목록에서 "방송 허용" 여부로 방을 어떻게 거를지 — 전체(기본)/허용만/비허용만 세 상태.
     * 체크박스(2상태)로는 "비방송만 보기"를 표현할 수 없어서(꺼짐이 "전체"만 뜻함) 순환 버튼으로 둔다. */
    public enum BroadcastFilter { ALL, ALLOWED_ONLY, DISALLOWED_ONLY }

    private static volatile BroadcastFilter broadcastFilter = loadBroadcastFilter();

    public static BroadcastFilter getBroadcastFilter() {
        return broadcastFilter;
    }

    public static void setBroadcastFilter(BroadcastFilter value) {
        if (broadcastFilter == value) return;
        broadcastFilter = value;
        updateSettingsFile(o -> o.addProperty("broadcastFilter", value.name()));
    }

    private static BroadcastFilter loadBroadcastFilter() {
        JsonObject o = readSettingsFile();
        if (o == null || !o.has("broadcastFilter")) return BroadcastFilter.ALL;
        try {
            return BroadcastFilter.valueOf(o.get("broadcastFilter").getAsString());
        } catch (IllegalArgumentException e) {
            return BroadcastFilter.ALL;
        }
    }

    /** 채널 문자열에 붙는 예약 태그 — 사용자가 직접 만드는 채널 목록(최대 {@link #MAX_CHANNEL_LENGTH}자,
     * 쉼표 구분)과는 별개로 공지 시에만 덧붙는다(setChannels로 저장되는 목록엔 안 들어간다). */
    private static final String BROADCAST_TAG = "broadcast";

    /** 공지용 채널 문자열 — {@link #isAllowBroadcast()}가 켜져 있으면 {@link #BROADCAST_TAG}를 덧붙인다.
     * and 모드(여러 채널을 하나로 묶어 보내는 규칙)에서도 그냥 붙인다 — {@link #roomVisible}로 실제 채널
     * 매칭에 쓰기 전에 {@link #stripBroadcastTag}로 먼저 떼어내는 쪽(PublicRoomBrowser)이 책임진다.
     * 방송 허용 여부는 사용자가 정한 채널 목록·and/or 규칙과는 독립적인 별개의 태그로 취급한다. */
    public static String announcedChannel() {
        List<String> parts = new ArrayList<>(channels);
        for (String s : streamerChannels) parts.add(STREAMER_TAG_PREFIX + s);
        if (allowBroadcast) parts.add(BROADCAST_TAG);
        return String.join(",", parts);
    }

    // ── 스트리머 채널 — 5개짜리 일반 채널과 별개인 칸. 쉼표로 여러 개, 항상 or(and 묶음에 안 들어간다). ──────────────
    // 이 방에 "이 스트리머를 위한 방"이라는 표시를 단다: 그 채널 이름을 가진 방송인이 들어오면(방송 허용 방에서만) 방 안 권한이 산다
    // (ExpelManager.streamerEntitled). 판정은 방장 모드가 서버 서명 roles 의 채널 이름과 대조해 내린다 — 공지 문자열은 목록 노출용일 뿐 권한의 근거가 아니다.

    /** 공지 문자열 안의 스트리머 채널 표지 — 일반 채널로 오해되지 않게 {@link #stripBroadcastTag}가 매칭 전에 떼어낸다. */
    private static final String STREAMER_TAG_PREFIX = "streamer=";
    /** 치지직 채널 이름 하나의 상한, 그리고 개수 상한(채널마다 lobby 소켓이 샤드 수만큼 필요해서 묶어 둔다). */
    public static final int MAX_STREAMER_CHANNEL_LENGTH = 30;
    public static final int MAX_STREAMER_CHANNELS = 5;

    private static volatile List<String> streamerChannels = loadStreamerChannels();

    public static List<String> getStreamerChannels() {
        return streamerChannels;
    }

    /** 입력란에 보이는 값("a,b") — 방 상태 전달·비교 키에도 쓴다. */
    public static String getStreamerChannel() {
        return String.join(",", streamerChannels);
    }

    /** 채널 이름 하나를 다듬는다 — 앞뒤 공백, 쉼표·제어 문자 제거, 길이 상한. */
    public static String cleanStreamerChannel(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == ',' || Character.isISOControl(c) || b.length() >= MAX_STREAMER_CHANNEL_LENGTH) continue;
            b.append(c);
        }
        return b.toString().trim();
    }

    /** 쉼표로 구분한 입력을 목록으로 — 빈 항목은 버리고(일반 태그와 달리 기본값이 없다) 대소문자 무시 중복 제거, 최대 {@link #MAX_STREAMER_CHANNELS}개. */
    public static List<String> parseStreamerChannels(String text) {
        List<String> out = new ArrayList<>();
        for (String part : (text == null ? "" : text).split(",", -1)) {
            String t = cleanStreamerChannel(part);
            if (t.isEmpty() || out.stream().anyMatch(o -> sameStreamerChannel(o, t))) continue;
            if (out.size() >= MAX_STREAMER_CHANNELS) break;
            out.add(t);
        }
        return List.copyOf(out);
    }

    public static void setStreamerChannel(String text) {
        List<String> v = parseStreamerChannels(text);
        if (v.equals(streamerChannels)) return;
        streamerChannels = v;
        updateRoomFile(o -> o.addProperty("streamerChannel", String.join(",", v)));
    }

    private static List<String> loadStreamerChannels() {
        JsonObject o = readRoomFile();
        return parseStreamerChannels(o == null || !o.has("streamerChannel") ? null : o.get("streamerChannel").getAsString());
    }

    /** 채널 이름 비교 — 전각/반각·대소문자·앞뒤 공백 차이는 같은 이름으로 본다. */
    public static boolean sameStreamerChannel(String a, String b) {
        if (a == null || b == null) return false;
        String x = streamerKey(a), y = streamerKey(b);
        return !x.isEmpty() && x.equals(y);
    }

    /** 쉼표로 이어 둔 스트리머 채널 목록(방 상태로 받은 값)에 이 이름이 있는지. */
    public static boolean streamerListHas(String csv, String name) {
        if (csv == null || name == null) return false;
        for (String part : csv.split(",")) if (sameStreamerChannel(part, name)) return true;
        return false;
    }

    private static String streamerKey(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC).trim().toLowerCase(java.util.Locale.ROOT);
    }

    /** 방 목록에서 받은 채널 문자열에 실린 스트리머 채널 이름들(없으면 빈 목록). */
    public static List<String> streamerTagsOf(String channelStr) {
        List<String> out = new ArrayList<>();
        if (channelStr == null) return out;
        for (String part : channelStr.split(",")) {
            String t = part.trim();
            if (t.regionMatches(true, 0, STREAMER_TAG_PREFIX, 0, STREAMER_TAG_PREFIX.length())) {
                String name = cleanStreamerChannel(t.substring(STREAMER_TAG_PREFIX.length()));
                if (!name.isEmpty() && out.size() < MAX_STREAMER_CHANNELS) out.add(name);
            }
        }
        return out;
    }

    /** 방 목록에서 받은 채널 문자열에 방송 허용 태그가 있는지 — {@link #isBroadcastOnly()} 필터용. */
    public static boolean isBroadcastTagged(String channelStr) {
        if (channelStr == null) return false;
        for (String part : channelStr.split(",")) {
            if (part.trim().equalsIgnoreCase(BROADCAST_TAG)) return true;
        }
        return false;
    }

    /** {@link #roomVisible}에 넘기기 전에 방송 태그를 떼어낸 채널 문자열 — and 묶음 채널 매칭이 방송
     * 태그 때문에 깨지지 않게(붙인 채로 넘기면 묶인 값 자체가 달라져 원래 겹쳐야 할 채널까지 안 보인다). */
    public static String stripBroadcastTag(String channelStr) {
        if (channelStr == null) return null;
        StringBuilder out = new StringBuilder();
        for (String part : channelStr.split(",", -1)) {
            if (part.trim().equalsIgnoreCase(BROADCAST_TAG)) continue;
            if (part.trim().regionMatches(true, 0, STREAMER_TAG_PREFIX, 0, STREAMER_TAG_PREFIX.length())) continue;
            if (out.length() > 0) out.append(',');
            out.append(part);
        }
        return out.toString();
    }

    /**
     * settings.json의 다른 키(예: channel)를 안 지우고 이 키만 갈아끼운다 — 예전엔
     * 각 설정이 자기 값 하나만 담은 JsonObject를 통째로 새로 만들어 파일 전체를
     * 덮어썼다. relayOnly/roomCategory처럼 서로 다른 설정이 같은 파일을 같이
     * 쓰는 상황에서, 하나를 바꾸면 다른 하나가 (다음 로드 때) 조용히 기본값으로
     * 되돌아가는 버그가 있었다 — UI 없이 파일을 직접 편집하던 옛 카테고리
     * 설정은 거의 안 드러났지만, 이제 채널처럼 화면에서 바로 바꾸는 설정이
     * 늘면서 실제로 부딫힐 수 있어 여기서 고쳤다.
     */
    private static void updateSettingsFile(java.util.function.Consumer<JsonObject> mutate) {
        updateFile(SETTINGS_FILE, mutate);
    }

    private static void updateRoomFile(java.util.function.Consumer<JsonObject> mutate) {
        updateFile(ROOM_FILE, mutate);
    }

    private static void updateFile(Path file, java.util.function.Consumer<JsonObject> mutate) {
        try {
            Files.createDirectories(CONFIG_DIR);
            JsonObject o = readFile(file);
            if (o == null) o = new JsonObject();
            mutate.accept(o);
            try (Writer w = Files.newBufferedWriter(file)) { // UTF-8 — 방 제목·태그의 한글
                GSON.toJson(o, w);
            }
        } catch (Exception e) {
            LOG.warn("[instant-p2p] {} save failed: {}", file.getFileName(), e.getMessage());
        }
    }

    private static JsonObject readSettingsFile() {
        return readFile(SETTINGS_FILE);
    }

    private static JsonObject readRoomFile() {
        return readFile(ROOM_FILE);
    }

    private static JsonObject readFile(Path file) {
        if (!Files.exists(file)) return null;
        try (Reader r = Files.newBufferedReader(file)) {
            return GSON.fromJson(r, JsonObject.class);
        } catch (Exception e) {
            LOG.warn("[instant-p2p] {} load failed: {}", file.getFileName(), e.getMessage());
            return null;
        }
    }

    /**
     * <b>공개 방 채널.</b>
     * <p>
     * 하나의 값이 호스팅/조회 양쪽에 다 쓰인다: 방을 공개로 열면 이 값이 그 방의
     * 채널로 태그되고(PublicRoomAnnouncer), 방 목록을 볼 때도 이 값으로 필터링된다
     * (RoomListScreen이 매 tick 다시 읽어 적용 — PublicRoomBrowser 자체는 필터링
     * 없이 모든 채널의 방을 다 들고 있다가, 화면이 그중 지금 채널과 일치하는
     * 것만 추려서 보여준다. 필터를 여기로 뺀 이유는, 그렇게 안 하면 채널을
     * 입력란에서 바로 바꿔도 다음 서버 브로드캐스트가 올 때까지 목록이 안
     * 바뀌어 보였기 때문) — 서로 다른 커뮤니티가 같은 공유 시그널링 relay
     * lobby를 나눠 써도 목록이 섞이지 않게 하기 위함. 기본값은 없다(태그 없음 = 모든 방), 대소문자는
     * 구분하지 않는다(오타로 채널이 갈리는 걸 막기 위한 선택 — 필요하면 나중에
     * 구분하게 바꿀 수 있다). 빈 문자열은 저장 시 기본값으로 되돌린다.
     */
    // 채널은 여러 개다 — 쉼표로 구분해 저장하고("normal,minedapple"), 방을 공개할 때 목록 전체와 or/and 규칙이
    // 같이 실려 나간다. 보는 쪽은 자기 채널 목록으로 그 규칙을 판정한다(roomVisible).
    private static volatile List<String> channels = loadChannels();
    /** 내 방을 공개할 때의 규칙 — true(and)면 접속자가 내 채널을 전부 갖고 있어야 보이고, false(or)면 하나만 겹쳐도 보인다. */
    private static volatile boolean channelAnd = loadChannelAnd();

    /** 내 채널(태그) 목록 — 비어 있으면 태그 없음. */
    public static List<String> getChannels() {
        return channels;
    }

    /** 방 공지에 실리는 채널 문자열("a,b") — 입력란 표시에도 그대로 쓴다. */
    public static String getChannel() {
        return String.join(",", channels);
    }

    /** 채널 목록 + 규칙을 한 문자열로 — 방 설정이 바뀌었는지 비교할 때 쓴다. */
    public static String getChannelKey() {
        return getChannel() + (channelAnd ? "&" : "|") + (streamerChannels.isEmpty() ? "" : "#s" + getStreamerChannel());
    }

    public static boolean isChannelAnd() {
        return channelAnd;
    }

    /** 내 방 목록 필터(접속자용)에 태그도 스트리머 채널도 없으면 방 목록이 모든 태그의 방을 한꺼번에 본다(서버가 모아 준다). */
    public static boolean seesAllRooms() {
        return watchStreamers.isEmpty() && watchChannels.isEmpty();
    }

    /** 방 목록 질문에 실리는 모드 버전 해시 — 모드 버전이 다른 방은 서로 안 보인다(publicRoomsLobbyId 주석). */
    public static String modVersionTag() {
        return versionTag();
    }

    public static void setChannelAnd(boolean value) {
        if (channelAnd == value) return;
        channelAnd = value;
        updateRoomFile(o -> o.addProperty("channelAnd", value));
    }

    /** 채널 개수 상한 — 채널마다 lobby에 접속(방장 1개, 구경꾼 샤드 수만큼)하므로 소켓 수를 묶어 둔다. */
    public static final int MAX_CHANNELS = 5;
    /** 채널 하나의 글자 수 상한 — 부하와는 무관(채널 이름은 고정 크기 해시로만 쓰인다), 칩 표시가 줄바꿈
     * 없이 들어가고 공지 payload 크기를 예측 가능하게 두기 위함. */
    public static final int MAX_CHANNEL_LENGTH = 24;

    /** 쉼표로 구분한 입력을 목록으로 — 공백은 걷어내고 빈 항목은 버린다(태그가 없으면 빈 목록 = 태그 없음).
     * 대소문자 무시 중복 제거, MAX_CHANNELS개까지, 채널 하나당 MAX_CHANNEL_LENGTH자까지(넘으면 자른다). */
    public static List<String> parseChannels(String text) {
        List<String> out = new ArrayList<>();
        String[] parts = (text == null ? "" : text).split(",", -1);
        for (String part : parts) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (t.length() > MAX_CHANNEL_LENGTH) t = t.substring(0, MAX_CHANNEL_LENGTH);
            if (out.stream().anyMatch(t::equalsIgnoreCase)) continue;
            if (out.size() >= MAX_CHANNELS) break;
            out.add(t);
        }
        return List.copyOf(out);
    }

    public static void setChannels(String text) {
        List<String> parsed = parseChannels(text);
        if (parsed.equals(channels)) return;
        channels = parsed;
        updateRoomFile(o -> o.addProperty("channels", String.join(",", parsed)));
    }

    /** 규칙을 적용한 "실제 채널" 목록 — or면 적은 채널 하나하나가 각각 채널이고, and면 전부를 묶은 채널 하나다
     * (소문자·정렬·입력 불가능한 구분 문자로 이어서, "a,b"를 and로 쓰는 사람끼리만 같은 값이 된다). lobby 이름과
     * 보임 판정이 둘 다 이 목록을 쓴다 — 채널이 하나라도 겹쳐야 서로 보인다. */
    public static List<String> effectiveChannels(List<String> channels, boolean and) {
        if (!and || channels.size() <= 1) return channels;
        return List.of(channels.stream().map(c -> c.toLowerCase(java.util.Locale.ROOT)).sorted()
                .collect(java.util.stream.Collectors.joining(String.valueOf(AND_SEPARATOR))));
    }

    /** 이 방이 내게 보이는지 — 방장의 실제 채널과 내 실제 채널이 하나라도 겹치면. 대소문자 구분 없음.
     * hostChannels 는 공지 문자열 그대로(방송·스트리머 표지는 여기서 뗀다). 스트리머 채널은 양쪽 모두 and/or와 무관하게 or 로 겹침을 본다:
     * 방의 스트리머 채널이 내 채널 중 하나이거나 내 스트리머 채널 중 하나와 같거나, 내 스트리머 채널이 방의 일반 채널 중 하나이면 보인다. */
    public static boolean roomVisible(String hostChannels, boolean hostAnd, List<String> mine, boolean mineAnd, List<String> myStreamers) {
        List<String> host = effectiveChannels(parseChannels(stripBroadcastTag(hostChannels)), hostAnd);
        List<String> me = effectiveChannels(mine, mineAnd);
        if (host.stream().anyMatch(h -> me.stream().anyMatch(h::equalsIgnoreCase))) return true;
        for (String hs : streamerTagsOf(hostChannels)) {
            if (me.stream().anyMatch(hs::equalsIgnoreCase) || myStreamers.stream().anyMatch(m -> sameStreamerChannel(hs, m))) return true;
        }
        return myStreamers.stream().anyMatch(m -> host.stream().anyMatch(m::equalsIgnoreCase));
    }

    /** and 묶음 채널의 구분 문자 — 입력란으로는 칠 수 없는 제어 문자라 "a&b" 같은 채널 이름과 안 겹친다. */
    private static final char AND_SEPARATOR = '\u001F';

    private static List<String> loadChannels() {
        JsonObject o = readRoomFile();
        return parseChannels(o == null || !o.has("channels") ? null : o.get("channels").getAsString());
    }

    private static boolean loadChannelAnd() {
        JsonObject o = readRoomFile();
        return o != null && o.has("channelAnd") && o.get("channelAnd").getAsBoolean();
    }

    /**
     * 공개 방 목록용 고정 lobby 경로 접두사("roomId" 자리에 들어가는 특수값).
     * 실제 초대 코드({@link kfc.udp.client.KfcudpClient} 참고, 대문자+숫자
     * 10자)와 절대 겹치지 않도록 소문자+밑줄로 구성했다. 공개 방을 연 호스트는
     * 전부 이 lobby들 중 하나에도 접속해서(자기 원래 방 lobby와는 별개) 자신을
     * peer로 announce하고, 방 목록 화면은 모든 샤드 lobby에 동시 접속해서 현재
     * peer 목록만 읽어 합친 걸 공개 방들로 나열한다 — 새 서버 인프라 없이 기존
     * VILLASframework signaling relay의 peer 목록 브로드캐스트를 그대로
     * 재사용하는 방식(PublicRoomAnnouncer/PublicRoomBrowser 참고).
     * <p>
     * <b>왜 하나가 아니라 여러 개로 샤딩하는가</b> — signaling 서버(session.go)는
     * 세션 하나에 모인 peer가 접속/해제될 때마다 그 세션에 모인 "모든" peer에게
     * 전체 목록을 다시 뿌린다({@code SendControlMessageToAllConnectedPeers}) —
     * 세션 하나에 몰리는 peer(호스트+관전자)가 많아질수록 이벤트 하나당 비용이
     * 같이 커지고, 그 세션은 자기 전용 goroutine 하나가 순차 처리하므로 코어를
     * 하나만 쓴다. lobby를 {@link #PUBLIC_ROOM_SHARD_COUNT}개로 쪼개면 각 lobby가
     * 별도 goroutine으로 독립적으로 돌아 여러 코어에 자연히 분산되고, lobby 하나당
     * peer 수도 대략 1/N로 줄어든다 — 서버 코드를 안 건드리고 클라이언트가 접속
     * 경로만 나눠 쓰는 것만으로 되는 개선이라 서버 재배포가 필요 없다.
     */
    private static final String PUBLIC_ROOMS_LOBBY_PREFIX = "__instant_p2p_public_rooms__";

    /** 공개 방 목록 lobby 샤드 개수 — 클래스 주석 참고. 서버 재배포 없이 이 상수만 바꾸면 된다. */
    public static final int PUBLIC_ROOM_SHARD_COUNT = 4;

    /** 방 코드를 이 개수의 샤드 중 하나로 결정적으로 배정한다(같은 코드는 항상 같은 샤드). */
    public static int publicRoomShardFor(String roomCode) {
        return kfc.udp.core.PublicRoomIds.shardFor(roomCode);
    }

    /** 채널 하나의 shard(0..{@link #PUBLIC_ROOM_SHARD_COUNT}-1)번 공개 방 목록 lobby의 실제 경로.
     * 모드 버전(MOD_VERSION)까지 해시에 같이 섞는다 — 모드 버전이 다르면(프로토콜이 다를 수 있음)
     * 그 방 공지·목록 갱신은 애초에 이 lobby로 안 온다. 마인크래프트 버전은 일부러 안 섞는다 —
     * 마인크래프트 버전이 달라도 방 자체는(회색으로) 보여야 하고, 실제 차단은 RoomEntry.
     * sameVersion()이 접속 시도만 막는 걸로 충분하다(다른 마인크래프트 버전끼리도 친구 방이
     * 열려있다는 사실 자체는 알 수 있게). 반면 모드 버전이 다른 방은 애초에 안 보여야 한다는
     * 요구라 lobby 자체를 모드 버전별로 나눴다 — "다른 버전 숨기기" 체크박스·회색 표시는
     * 이제 마인크래프트 버전 불일치에만 걸린다(모드 버전 불일치는 항상 lobby 단에서 걸러짐). */
    public static String publicRoomsLobbyId(String channel, int shard) {
        // 채널 이름·모드 버전 둘 다 해시로만 나간다(서버 로그·URL에 원문이 안 남게).
        return kfc.udp.core.PublicRoomIds.lobbyId(channel, shard, MOD_VERSION);
    }

    /** MOD_VERSION의 SHA-256 앞 8바이트 — publicRoomsLobbyId 주석 참고. 마인크래프트 버전은
     * 일부러 안 섞는다(같은 주석). */
    private static String versionTag() {
        return kfc.udp.core.PublicRoomIds.versionTag(MOD_VERSION);
    }

    private static String sha256Prefix8(String s) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private P2PConfig() {}

    // ── 방 목록을 볼 때의 필터(접속자용) — 방을 여는 값(room.json 의 channels 등, 방장용)과 따로 둔다. 이 PC 의 settings.json 에만 있다. ──

    private static volatile List<String> watchChannels = parseChannels(settingsString("watchChannels"));
    private static volatile boolean watchAnd = loadWatchAnd();
    private static volatile List<String> watchStreamers = parseStreamerChannels(settingsString("watchStreamerChannel"));

    private static String settingsString(String key) {
        JsonObject o = readSettingsFile();
        return o == null || !o.has(key) ? null : o.get(key).getAsString();
    }

    private static boolean loadWatchAnd() {
        JsonObject o = readSettingsFile();
        return o != null && o.has("watchChannelAnd") && o.get("watchChannelAnd").getAsBoolean();
    }

    public static List<String> getWatchChannels() { return watchChannels; }

    public static String getWatchChannel() { return String.join(",", watchChannels); }

    public static boolean isWatchAnd() { return watchAnd; }

    public static List<String> getWatchStreamerChannels() { return watchStreamers; }

    public static String getWatchStreamerChannel() { return String.join(",", watchStreamers); }

    /** 필터가 바뀌었는지 비교하는 문자열(방 목록 캐시 키). */
    public static String getWatchKey() {
        return getWatchChannel() + (watchAnd ? "&" : "|") + (watchStreamers.isEmpty() ? "" : "#s" + getWatchStreamerChannel());
    }

    public static void setWatch(String tags, boolean and, String streamers) {
        List<String> t = parseChannels(tags), s = parseStreamerChannels(streamers);
        watchChannels = t;
        watchAnd = and;
        watchStreamers = s;
        updateSettingsFile(o -> {
            o.addProperty("watchChannels", String.join(",", t));
            o.addProperty("watchChannelAnd", and);
            o.addProperty("watchStreamerChannel", String.join(",", s));
        });
    }
}
