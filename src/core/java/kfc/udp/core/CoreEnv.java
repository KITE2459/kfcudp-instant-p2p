package kfc.udp.core;

import kfc.udp.core.quic.HostHooks;

/**
 * 코어가 실행되는 환경이 코어에 제공하는 것 — 클라이언트 모드(ClientCoreEnv), 이후 Fabric 서버 모드·Paper·Velocity 가 각자 구현한다.
 * 마인크래프트를 아는 코드는 전부 이 인터페이스의 구현 쪽에 있다.
 */
public interface CoreEnv {

    // ---- 식별 ----
    /** 이 모드(어댑터)의 버전 — 서버가 최소 버전·공방 분리에 쓴다. */
    String modVersion();

    /** 마인크래프트 버전 — 방 목록의 "다른 버전" 표시에 쓴다. */
    String mcVersion();

    /** 방장 쪽에 ViaVersion 이 있어 더 새 마인크래프트 접속자도 받는지 — 공개 방 버전에 {@code +} 를 붙여 알린다(방 목록이 접속 가능으로 본다). */
    default boolean acceptsNewerClients() { return false; }

    /** 방장 쪽에 ViaBackwards 도 있어 더 낮은 버전 접속자를 받는지 — {@code -}. */
    default boolean acceptsOlderClients() { return false; }

    /** 마인크래프트 프로토콜 번호 — 같으면 바닐라끼리 그대로 접속된다. 모르면 0. */
    default int mcProtocol() { return 0; }

    // ---- 주소 ----
    /** 시그널링 웹소켓 주소(wss://…). */
    String signalingUrl();

    /** 같은 서버의 HTTP 주소(https://…) — REST API(방 목록·역할·버전). */
    String signalingHttpUrl();

    String stunUrl();

    String turnUrl();

    // ---- 정책·신원·번역 ----
    /** 「중계 통신 강제」 — 직접 연결을 시도하지 않고 TURN 중계로만 잇는다(내 IP 가 상대에게 가지 않게). */
    boolean relayOnly();

    AuthProvider auth();

    /** 사용자에게 보일 문장 — 번역 키({@code err.busy} 등)를 사용자 언어로. 서버 모드는 영어 기본값을 줄 수 있다. */
    String t(String key);

    /** 시그널링 접속 기록에 붙는 버전 정보 쿼리({@code v=…&mc=…&j=…}) — 서버가 관리 화면에서 어떤 버전이 쓰이는지 보려고. */
    String clientInfo();

    // ---- 호스트 쪽 ----
    /** 방장 쪽 이벤트 연결 고리(터널 포트→실제 IP, 방 정보, 채팅 창 조회 등). */
    HostHooks hostHooks();

    /** 공개 방 공지 설정. */
    PublicRoomEnv publicRoom();

    // ---- 선택 값 ----
    // ---- 선택 콜백 ----
    /** 방장 또는 접속자 세션을 시작하기 직전 — 역할 배지 같은 것을 미리 받아 두는 자리. */
    default void onSessionStart() {}

    /** 방이 가득 차서 입장 대기 중이다(대기 초, 최대 초) — 접속 화면에 보여 준다. */
    default void onRoomBusyWait(int waitSec, int maxSec) {}

    /** 서버가 접속을 거절하며 사유 코드를 줬다({@code need-consent-host} 등) — 클라이언트는 이 PC 의 동의 기록을 지우는 데 쓴다. */
    default void onReject(String code) {}

    // ---- 게임(클라이언트) 쪽이 채워 주는 것 — 서버 어댑터는 안 쓴다 ----
    /** 플레이어의 게임 세션(모장 joinServer 에 쓴다). 서버 어댑터는 null. */
    default kfc.udp.core.auth.McSession session() { return null; }

    /** 게임이 실제로 읽은 이 모드의 jar(자동 업데이트가 갈아끼운다·해시를 낸다). 개발 환경처럼 jar 가 아니면 null. */
    default java.nio.file.Path ownJar() { return null; }

    /** 게임 스레드에서 실행한다(클라이언트). 게임이 없으면 그냥 지금 실행. */
    default void runOnGameThread(Runnable r) { r.run(); }

    /** 이 PC 플레이어의 채팅창에 번역 문장을 띄운다(클라이언트). 서버 어댑터는 무시. */
    default void tellLocal(String key, Object... args) {}

    /** 화면 구석 알림(토스트). 서버 어댑터는 무시. */
    default void toast(String titleKey, String bodyKey, Object... bodyArgs) {}

    /** 이 사람을 채팅에서 숨기거나 숨김을 푼다(바닐라 "채팅에서 숨기기" 연동, 클라이언트). */
    default void hideChat(String uuid, boolean hide) {}

    /** 서버·방장이 알려 준 최신 모드 버전 문자열 — 내 것보다 높으면 서명된 매니페스트를 확인해 알린다(클라이언트). 값은 확인의 계기로만 쓴다. */
    default void onLatestVersionHint(String latest) {}

    // ---- 클라이언트의 방·채팅·세계 정보(게임이 채운다) ----
    /** 내가 방장으로 연 방의 코드. 방장이 아니면 null. */
    default String activeRoomCode() { return null; }

    /** 채팅 한 줄의 서명 증거를 뽑는다(게임 스레드). 서명이 없는 플레이어 채팅이면 {@code Proof.UNSIGNED}, 증거가 없으면 null. */
    default kfc.udp.core.chat.Proof captureChatProof(Object message, Object profile) { return null; }

    /** 지금 보이는 월드의 표지판·책 스냅샷(신고 증거) — 월드가 없으면 빈 배열. */
    default com.google.gson.JsonArray captureSigns() { return new com.google.gson.JsonArray(); }

    default com.google.gson.JsonArray captureBooks() { return new com.google.gson.JsonArray(); }

    /** 접속 세션 식별용 — 참조가 바뀌면 새 접속이다. 접속 중이 아니면 null. */
    default Object currentSession() { return null; }

    /** 같은 월드의 다른 플레이어(나 제외), 이름순. */
    default java.util.List<kfc.udp.core.moderation.BanList.BannedEntry> onlinePlayers() { return java.util.List.of(); }
}
