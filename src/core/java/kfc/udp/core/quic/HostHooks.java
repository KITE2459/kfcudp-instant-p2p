package kfc.udp.core.quic;

/**
 * {@link QuicHost}가 게임에 기대는 것들 — 전부 여기로 모아 주입받는다.
 * <p>
 * <b>왜 인터페이스인가</b> — {@code QuicHost}가 {@code P2PBanManager}를 직접 부르면 마인크래프트
 * 클래스({@code Text} 등)를 딸려 끌고 와서, 게임 밖에서는 {@code NoClassDefFoundError}로 죽는다.
 * 그러면 {@link QuicProbe}(혼자서 NAT 통과를 검증하는 하니스)가 호스트 쪽을 시험할 수 없다.
 * 시그널링·STUN 주소를 생성자로 받는 것과 같은 이유다.
 * <p>
 * 게임 안에서는 {@link QuicBridge}가 {@code P2PBanManager}에 연결해 주고, 하니스는 {@link #NONE}을 쓴다.
 */
public interface HostHooks {

    /**
     * 터널 로컬 포트 → 접속자의 실제 IP를 기록한다. 터널을 지나면 모든 접속자가 127.0.0.1로
     * 보이므로 이게 없으면 IP 밴이 먹지 않는다.
     */
    void registerTunnelPort(int localPort, String realIp);

    /** 스트림이 닫히면 해제한다 — OS가 로컬 포트를 재사용하므로 남겨두면 엉뚱한 IP를 가리킨다. */
    void unregisterTunnelPort(int localPort);

    /** 터널 포트의 직결/중계 상태를 읽는 함수를 단다 — 중계 출처는 IP 매핑을 안 하므로 참여 메시지의 (중계 통신)은 이 포트로 찾는다. */
    default void registerTunnelType(int localPort, java.util.function.Supplier<Boolean> relayed) {}

    /**
     * 「중계 통신 강제」가 <b>지금</b> 켜져 있는지. 값이 아니라 함수인 이유는, 방장이 방을 연 뒤에
     * 체크박스를 켰을 때도 <b>다음 접속자부터</b> 적용돼야 하기 때문이다 — 예전 WebRTC 호스트는
     * 접속자마다 PeerConnection 을 새로 만들며 ICE 설정을 그때 읽어서 자연히 그렇게 동작했다.
     */
    boolean relayOnlyNow();

    /**
     * 접속자의 실제 IP → 직결/중계 여부. 방장 화면의 "참여했습니다" 메시지 접미사에 쓰인다
     * ({@code PlayerJoinMessageMixin}) — 이게 없으면 방장은 접속자의 연결 방식을 볼 수 없다.
     */
    void registerConnectionType(String realIp, boolean usesRelay);

    /**
     * 입장 전 확인(RoomMembersProbe)에 돌려줄 접속자 해시 — 방 코드로 솔팅돼 있어 받는 쪽은
     * 자기 차단 목록과 대조만 할 수 있다.
     */
    String onlinePlayerHashes(String roomId);

    /**
     * 서버의 접속 기록에 같이 보낼 버전 정보(예: {@code v=1.4.3&mc=1.21.5}) — 관리 화면(p2p-lookup)에서 어떤 버전이
     * 쓰이는지 본다. 이미 URL 인코딩된 상태여야 하고, 보낼 게 없으면 빈 문자열.
     */
    default String clientInfo() { return ""; }

    /**
     * 서버의 호스트 로그에 보낼 방 설정(JSON 객체 문자열: 공개 여부·제목·최대 인원·옵션). 방 정보가 아직 없으면 빈 문자열.
     * 방장이 방을 열거나 설정을 바꿀 때 {@link QuicHost#pushRoomInfo()} 가 이걸 읽어 보낸다.
     */
    default String roomInfo() { return ""; }

    /** 방장의 밴·허용 목록(JSON) — 서버가 접속 협상 전에 적용한다. 보낼 게 없으면 빈 문자열. */
    default String roomAcl() { return ""; }

    /** 랑데부(방 유지) 연결 상태 — false 면 reason("401"/"403"/"426"/"net")과 함께, 복구되면 true. 방장에게 알리는 용도(예전엔 끊겨도 아무 말이 없었다). */
    default void onSignaling(boolean up, String reason) {}

    /** 모르는 주소가 UDP 로 퍼붓는 홍수를 걸러내는 방어가 켜졌다(true)/꺼졌다(false) — 방장에게 알리는 용도. */
    default void onFloodDefense(boolean on) {}

    /** 랑데부 서버가 방장에게 보낸 안내(예: {@code "unsigned"} — 채팅 서명을 강제하지 않아 공개 목록에서 빠졌다). */
    default void onServerNotice(String notice) {}

    /**
     * 서버가 신고 교차 확인으로 물은 시간대(epoch ms)의 채팅을 JSON 배열 문자열로 — {@code [{"t":…,"from":"…","line":"…"}]}.
     * 이 방에서 받은 채팅이 없으면 {@code "[]"}. 평소엔 아무것도 보내지 않고, 서버가 물을 때만 답한다.
     */
    default String chatWindow(long fromMs, long toMs, String room) { return "[]"; }

    /**
     * 서버가 신고 교차 확인으로 물은 간판 위치({@code [{i,d,x,y,z}]})의 글을 이 PC의 월드에서 읽어 {@code [{i,text}]} 로. 모르면 빈 배열.
     * 평소엔 아무것도 보내지 않고, 서버가 물을 때만 답한다.
     */
    default com.google.gson.JsonArray signTexts(com.google.gson.JsonArray items) { return new com.google.gson.JsonArray(); }

    /** 서버가 신고 교차 확인으로 물은 책 위치({@code [{i,src,…}]})의 내용 해시를 이 PC의 월드에서 읽어 {@code [{i,h}]} 로. 모르면 빈 배열. */
    default com.google.gson.JsonArray bookHashes(com.google.gson.JsonArray items) { return new com.google.gson.JsonArray(); }

    /**
     * 방장 인증 토큰(정품 확인 또는 서버의 예외 목록) — 랑데부 서버가 이게 없으면 방장 연결을 받지 않는다.
     * 없으면 null. <b>블로킹</b>일 수 있다(처음 한 번은 네트워크를 탄다).
     */
    default String authToken() { return null; }

    /** 랑데뷰 서버가 방장 토큰을 거절했다(401) — 다음 재접속에서 {@link #authToken}이 새 토큰을 받게 버린다. */
    default void authRejected() {}

    /** 하니스·테스트용 no-op. */
    HostHooks NONE = new HostHooks() {
        @Override public boolean relayOnlyNow() { return false; }
        @Override public void registerTunnelPort(int localPort, String realIp) {}
        @Override public void unregisterTunnelPort(int localPort) {}
        @Override public void registerConnectionType(String realIp, boolean usesRelay) {}
        @Override public String onlinePlayerHashes(String roomId) { return ""; }
    };
}
