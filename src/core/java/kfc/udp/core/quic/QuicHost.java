package kfc.udp.core.quic;

import kfc.udp.core.signaling.SignalingMsg;
import kfc.udp.core.signaling.WebSocketClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tech.kwik.core.QuicConnection;
import tech.kwik.core.QuicStream;
import tech.kwik.core.server.ApplicationProtocolConnection;
import tech.kwik.core.server.ApplicationProtocolConnectionFactory;
import tech.kwik.core.server.ServerConnection;
import tech.kwik.core.server.ServerConnectionConfig;
import tech.kwik.core.server.ServerConnector;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * QUIC 방장 — 접속자의 QUIC 스트림을 열린 LAN 포트로 잇는다.
 * <p>
 * <b>시그널링은 랑데부 서버가 짝을 맺어 준다</b>({@code /rv/{roomId}/host}, 서버 rendezvous.go).
 * 접속자가 오면 서버가 sid 를 정해 {@code join} 으로 알려 주고, 그 접속자와의 메시지는 sid 를 붙여
 * 오간다. 우리는 {@code description("quic-answer", 지문)} 과 후보({@code "ip port typ"} 한 줄)를
 * 보내고, 접속자 후보는 트리클로 받는다. 다른 접속자는 이 대화를 볼 수도 끼어들 수도 없다.
 * <b>소켓은 하나다.</b> 접속자마다 따로 열지 않는다 — UDP 소켓 하나로 여러 상대를 받을 수 있고
 * QUIC이 connection ID로 알아서 구분한다. 그 소켓을 {@link QuicIce} 가 STUN용으로 같이 쓰므로
 * 홀펀칭으로 뚫은 5-tuple 위에서 QUIC이 그대로 돈다.
 * <p>
 * <b>방장은 {@code punch()} 결과를 쓰지 않는다</b> — 접속자의 QUIC Initial이 어느 주소로 오든
 * ServerConnector가 받으므로, 방장 쪽 할 일은 자기 NAT에 구멍을 내는 것(= 접속자 후보로 체크를
 * 쏘는 것)과 접속자의 체크에 응답하는 것뿐이다.
 */
public final class QuicHost {

    private static final Logger LOG = LoggerFactory.getLogger("quic-host");

    /** ALPN — QUIC은 응용 프로토콜 이름이 필수다. 양쪽이 같아야 한다. */
    static final String ALPN = "instant-p2p";
    static final String MSG_ANSWER = "quic-answer";
    static final String MSG_OFFER = "quic-offer";
    /** 방장이 「중계 통신 강제」인데 중계 계정이 없다 — 알릴 후보가 없으니 접속자가 30초 기다리지 않게 바로 알린다. */
    static final String MSG_NO_RELAY = "quic-no-relay";
    /** 방장이 동시 협상 자리가 다 차서 바로 받지 못했다 — 접속자가 15초를 기다리다 영문 모르는 실패를 보지 않게 바로 알린다. */
    static final String MSG_BUSY = "quic-busy";
    /** 협상 자리가 찼을 때 자리가 나기를 기다리는 한도. 정상 협상은 1초 안에 끝나 자리를 돌려준다. */
    private static final long NEGOTIATE_WAIT_MS = 4_000;

    private static final int DIAL_TIMEOUT_MS = 5_000;
    /** 접속자의 2단계 시도(직결 2초 + 중계 30초)보다 길어야 방장이 먼저 포기하지 않는다. */
    private static final long PUNCH_MS = 35_000;
    /** 랑데부가 끊겼을 때 재접속 간격 — 끊긴 채로 두면 방이 조용히 접속 불가가 된다. */
    private static final long INITIAL_BACKOFF_MS = 1_000;
    private static final long MAX_BACKOFF_MS = 30_000;

    private final HostHooks hooks;

    private final String turnUrl;
    private final String turnUser;
    private final String turnPass;
    private final String signalingUrl;
    private final String stunUrl;
    private final String roomId;
    private final String targetHost;
    private final int targetPort;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile ServerConnector server;
    private volatile QuicIce ice;
    private volatile WebSocketClient lobby;
    private volatile String fingerprint;
    private volatile List<QuicIce.Candidate> candidates = List.of();
    private volatile long backoffMs = INITIAL_BACKOFF_MS;
    private volatile long lobbyUpSince;

    /**
     * 지금 붙어 있는 접속자 연결. 방을 닫을 때 <b>우리가 먼저 닫아</b> kwik 의 종료 대기를 비운다
     * ({@link #close()} 주석). 끊기면 리스너가 빼 주므로 오래 살아도 쌓이지 않는다.
     */
    private final java.util.Set<QuicConnection> live = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 협상 중인 접속자(서버가 붙여 준 sid) → 그 접속자가 보낸 후보. 후보는 sid 로 여기 모인다. */
    private final Map<String, List<QuicIce.Candidate>> joiners = new ConcurrentHashMap<>();

    /** sid → 진행 중인 협상. 접속자가 떠나면(leave) 끊는다 — 안 끊으면 떠난 접속자에게 35초 동안 체크를
     *  보내며 협상 자리(negotiating)를 붙잡아, 그 사이 다시 들어온 사람이 "동시 협상이 너무 많다"로 막혔다. */
    private final Map<String, java.util.concurrent.Future<?>> negotiations = new ConcurrentHashMap<>();

    /**
     * 랑데부 서버에서 이 방 코드를 잡아 두는 비밀. 방장이 잠깐 끊겼다 다시 붙어도 같은 key 여야 방을
     * 되찾을 수 있다 — 코드만 아는 남이 그 사이 방장 자리를 가로채지 못하게(서버 rendezvous.go).
     */
    private volatile String hostKey = java.util.UUID.randomUUID().toString().replace("-", "");

    /**
     * 방 코드를 지키는 열쇠를 정한다(start 전에). 기본은 방마다 무작위 값이라 같은 코드로 곧바로 다시 열면 시그널링이 "다른 열쇠가 잡은 방"으로 보고 한동안 409 로 거절한다.
     * 코드가 고정인 서버 어댑터는 열쇠도 설정 파일에 두고 재시작·재로드 때 같은 값을 써서 바로 다시 붙는다. 열쇠는 비밀이다 — 로그에 남기지 않는다.
     */
    public void useHostKey(String key) {
        if (key != null && key.matches("[A-Za-z0-9]{16,64}")) this.hostKey = key;
    }

    /** 동시에 진행하는 접속 협상 수 상한(onJoin 주석). */
    private final java.util.concurrent.Semaphore negotiating = new java.util.concurrent.Semaphore(4);

    /**
     * 접속 표 — 랑데부로 협상한 접속자에게만 주는 일회용 무작위 값(값 = 만료 시각). 접속자는 <b>모든 스트림의
     * 맨 앞 {@link #TICKET_BYTES} 바이트</b>에 이걸 싣고, 방장은 표가 맞는 연결만 받는다.
     * <p>
     * 왜 필요한가 — 방장의 UDP 주소는 접속자 전원(공개 방이면 누구나)에게 후보로 나가는데, QUIC 서버는 그
     * 포트로 오는 연결을 <b>누구에게서나</b> 받는다. 그러면 랑데부의 접속 제한(방당 8명·IP당 분당 20회·동시
     * 협상 4개)을 통째로 건너뛰고 직접 들어와, 연결마다 스트림 100개 × (스레드 + 마크 서버로의 TCP)를 만들어
     * 방장 PC 를 마비시킬 수 있었다(WebRTC 는 협상한 상대만 연결됐다).
     * <p>
     * 표는 스트림 데이터 안에 실어 <b>암호화된 뒤</b>에 나간다 — ALPN 에 싣는 방법도 있지만 그건 핸드셰이크에
     * 평문으로 나가 같은 망의 누구나 볼 수 있고, kwik 의 ALPN 등록부는 도중에 바꿀 수 없다. 표 없는 연결은
     * 첫 스트림에서 {@link #TICKET_WAIT_MS} 안에 연결째 끊긴다.
     */
    private final Map<String, Long> tickets = new ConcurrentHashMap<>();
    /**
     * 터널로 트래픽을 퍼부은 접속자의 실제 IP → 이 시각까지 받지 않는다. IP 는 이 맵 안에서만 쓰고 로그·화면에 내지 않는다.
     * 접속자는 방장에게 이동·채팅 같은 작은 패킷만 보내므로, 한도({@link #UP_RATE})를 계속 넘는 건 정상 플레이가 아니다.
     */
    private final Map<String, Long> denied = new ConcurrentHashMap<>();
    /** 같은 IP 에서 동시에 붙을 수 있는 연결 수 — 한 집·한 학교에서 여럿이 들어와도 되는 값. 한 사람이 연결을 수십 개 열어 늘리는 걸 막는다. */
    private static final int MAX_CONN_PER_IP = 6;
    private final Map<String, Integer> connsPerIp = new ConcurrentHashMap<>();
    private static final double UP_RATE = 1_000_000;       // 접속자→방장 초당 바이트(연결 하나, 모든 스트림 합)
    private static final double UP_BURST = 2_000_000;
    private static final long UP_MAX_BLOCKED_MS = 20_000;  // 1분 중 이만큼 넘게 막히면 퍼붓는 것으로 본다
    private static final long DENY_MS = 10 * 60_000L;
    private final Map<QuicConnection, QuicPump.Throttle> throttles = new ConcurrentHashMap<>();
    /** 표(hex) → 그 표를 받은 접속자의 sid. 표가 확인되면 연결이 어느 sid 인지 알 수 있어, 서버 로그에 입·퇴장을 남길 수 있다. */
    private final Map<String, String> ticketSid = new ConcurrentHashMap<>();
    /** 지금 붙어 있는(표를 확인받은) 접속자 연결 → sid, 그리고 그 연결의 중계 여부. */
    private final Map<QuicConnection, String> connSid = new ConcurrentHashMap<>();
    private final Map<QuicConnection, Boolean> connRelay = new ConcurrentHashMap<>();
    static final int TICKET_BYTES = 16;
    /** 표 유효 시간 — 접속자가 핸드셰이크를 몇 번 시도해도 넉넉하되 오래 두지는 않는다. */
    private static final long TICKET_TTL_MS = 120_000;
    /** 첫 스트림에서 표를 읽을 때까지 기다리는 한도. kwik 스트림 읽기엔 시간 제한이 없어 연결을 닫아 깨운다. */
    private static final long TICKET_WAIT_MS = 3_000;
    /** 표를 아직 못 낸(확인 중인) 연결의 동시 상한 — 표 없는 연결이 몰려도 스레드가 무한히 늘지 않게. */
    private final java.util.concurrent.Semaphore unauth = new java.util.concurrent.Semaphore(32);
    /** 표를 아직 못 낸 연결의 주소별 동시 상한 — 한 곳이 전체 풀(32)을 다 차지해 정상 접속자를 막지 못하게. */
    private final Map<String, Integer> unauthPerIp = new ConcurrentHashMap<>();
    private static final int MAX_UNAUTH_PER_IP = 3;
    private final java.util.concurrent.ScheduledExecutorService watchdog =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "quic-host-watchdog");
                t.setDaemon(true);
                return t;
            });
    private static final java.security.SecureRandom RNG = new java.security.SecureRandom();
    private volatile long lastRogueLog;
    private final java.util.concurrent.atomic.AtomicInteger chatAnswers = new java.util.concurrent.atomic.AtomicInteger();
    private volatile long chatAnswerWindow;
    private final java.util.concurrent.atomic.AtomicInteger signAnswers = new java.util.concurrent.atomic.AtomicInteger();
    private volatile long signAnswerWindow;

    private final ExecutorService worker = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "quic-host-worker");
        t.setDaemon(true);
        return t;
    });

    /**
     * @param signalingUrl 시그널링 WS 루트, @param stunUrl {@code stun:HOST:PORT}.
     *        {@code P2PConfig} 를 직접 읽지 않는 건 이 클래스가 게임 밖(독립 하니스)에서도
     *        돌아야 하기 때문이다 — P2PConfig 는 정적 초기화에서 FabricLoader 를 건드린다.
     *        게임 안에서는 {@link QuicBridge} 가 P2PConfig 값을 넣어 준다.
     * @param hooks 게임 연동점(IP 밴 매핑·접속자 해시) — 같은 이유로 주입받는다({@link HostHooks}).
     */
    public QuicHost(String roomId, String target, String signalingUrl, String stunUrl,
                    String turnUrl, String turnUser, String turnPass, HostHooks hooks) {
        this.turnUrl = turnUrl;
        this.turnUser = turnUser;
        this.turnPass = turnPass;
        this.hooks = hooks != null ? hooks : HostHooks.NONE;
        this.signalingUrl = signalingUrl;
        this.stunUrl = stunUrl;
        this.roomId = roomId;
        int colon = target.lastIndexOf(':');
        this.targetHost = colon > 0 ? target.substring(0, colon) : target;
        this.targetPort = colon > 0 ? Integer.parseInt(target.substring(colon + 1)) : 25565;
    }

    public void start() throws Exception {
        if (!running.compareAndSet(false, true)) return;

        // kwik 의 ServerConnector.close() 는 모든 연결의 종료 핸드셰이크를 기다리는데, 그 기본
        // 상한이 30초다(DEFAULT_CLOSE_TIMEOUT_IN_SECONDS). 접속자 중 이미 끊긴 사람이나 중계로
        // 붙은 사람이 있으면 각각 타임아웃을 써서, 월드를 닫을 때 31초가 걸렸다(실측).
        // 그건 오래 사는 서버에는 맞는 기본값이지만 "플레이어가 월드를 닫았다" 에는 안 맞는다.
        // public static 이고 final 이 아니라 조정하도록 열어 둔 값이다.
        tech.kwik.core.server.impl.ServerConnectorImpl.DEFAULT_CLOSE_TIMEOUT_IN_SECONDS = 2;

        QuicCert.Identity id = QuicCert.generate();
        fingerprint = id.fingerprint();

        // 순서가 중요하다 — 후보 수집은 소켓을 직접 읽으므로 ServerConnector 를 띄우기 전에 끝내야
        // 한다. 띄운 뒤엔 kwik 이 수신 루프를 가져가고, 그 다음부터 STUN 은 IceSocket 이 가로챈다.
        // 소켓 전체를 막는 relayOnly 는 끈다(false). 방장의 중계 여부는 <b>접속자마다</b> 그 순간
        // 설정(relayNow)으로 정하고, 중계로 들어온 상대에겐 중계로만 답한다(IceSocket.viaRelayPeers).
        // 방을 연 시점의 값을 박으면 방을 연 채 설정을 바꿨을 때 직결이 통째로 막힌다.
        QuicIce agent = new QuicIce(stunUrl, false);
        ice = agent;
        agent.onFlood = hooks::onFloodDefense;
        // TURN 은 후보 수집보다 먼저 — allocation 이 relay 후보의 재료다. 실패하면 홀펀칭만 쓴다.
        agent.enableTurn(turnUrl, turnUser, turnPass);
        // 중계 자리를 못 잡았으면(서버가 그 순간 응답을 못 했다 등) 짧게 두 번 더 해 본다 — 한 번 실패하면 이 방은 하루 종일 중계 후보가 없어, 직결이 안 되는 접속자는 계속 못 들어온다.
        // 커넥터가 수신 루프를 가져가기 전이라 지금만 안전하게 할 수 있다.
        for (int i = 0; i < 2 && turnUser != null && turnUrl != null && !agent.hasTurn(); i++) {
            try {
                Thread.sleep(700);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            agent.enableTurn(turnUrl, turnUser, turnPass);
        }
        candidates = agent.gather();

        server = ServerConnector.builder()
                .withSocket(agent.socket())
                .withKeyStore(id.keyStore(), QuicCert.ALIAS, QuicCert.PASSWORD)
                .withSupportedVersion(QuicConnection.QuicVersion.V1)
                // Retry 필수 — 첫 패킷(Initial)에 서버가 보낸 토큰이 돌아오기 전에는 연결 객체(스레드 2~3개 + 암호 계산)를 만들지 않는다.
                // 이게 없으면 Initial 패킷만 보내고 끝내는 연결(출발지 위조 포함)을 수백 개만 보내도 방장 PC 의 스레드·CPU 가 바닥나고,
                // 위조한 주소로 ServerHello 를 증폭해 쏘게 된다. 접속자(kwik 클라이언트)는 Retry 를 자동으로 처리한다(왕복 1번 추가).
                // 주의: withConfiguration 은 kwik 의 기본 설정을 <b>통째로 바꾼다</b> — 아래 값은 kwik 기본값을 그대로 적은 것이다(스트림 수를 안 적으면 0 으로 합쳐져
                // 접속자가 스트림을 못 연다). 달라지는 건 retryRequired 하나.
                .withConfiguration(ServerConnectionConfig.builder()
                        .maxIdleTimeoutInSeconds(30)
                        .maxUnidirectionalStreamBufferSize(1_000_000)
                        .maxBidirectionalStreamBufferSize(1_000_000)
                        .maxConnectionBufferSize(10_000_000)
                        .maxOpenPeerInitiatedUnidirectionalStreams(10)
                        .maxOpenPeerInitiatedBidirectionalStreams(100)
                        .retryRequired(true)
                        .connectionIdLength(8)
                        .build())
                .withLogger(KwikLog.quiet())   // 필수(기본값 없음). NullLogger 로 두면 kwik 경고를 다 버린다
                .build();
        server.registerApplicationProtocol(ALPN, new TunnelFactory());
        server.start();

        LOG.info("[quic-host] listening port={} target={}:{}", agent.localPort(), targetHost, targetPort);
        // 공인 주소가 바뀌었는지 30초마다 확인한다 — 방을 열 때 알아낸 주소가 죽은 주소가 되면 새 접속자만 못 들어온다(QuicIce 의 같은 이름 주석).
        agent.startReflexRefresh(30_000, this::onReflexive);
        agent.startRelayWatch(60_000, () -> candidates = agent.withCurrentRelay(candidates)); // 중계 경로가 죽으면 새로 잡고, 새 접속자에게는 새 중계 주소를 알린다

        openLobby();
    }

    /** STUN 이 알려 준 지금 공인 주소 — 후보가 달라졌으면(주소 변경·로컬 주소 변경·처음엔 실패했던 STUN 이 이제 됨) 후보를 새로 만든다. 이후 협상부터 새 후보가 나간다. */
    private void onReflexive(java.net.InetSocketAddress mapped) {
        QuicIce agent = ice;
        if (agent == null || !running.get()) return;
        List<QuicIce.Candidate> fresh = agent.regather(mapped);
        List<QuicIce.Candidate> cur = agent.withCurrentRelay(candidates);
        if (new java.util.HashSet<>(fresh).equals(new java.util.HashSet<>(cur))) return;
        candidates = fresh;
        LOG.info("[quic-host] 공인/로컬 주소가 바뀌어 후보를 새로 만들었다 — 이후 접속자부터 새 주소를 쓴다");
    }

    /**
     * 방을 닫는다. <b>정리는 별도 스레드에서 한다 — 부르는 쪽(월드 종료 경로의 렌더 스레드)을
     * 막으면 게임이 그대로 멈춘다.</b>
     * <p>
     * 실제로 그랬다: 접속자 5명(여러 명 중계)인 방을 닫을 때 렌더 스레드가 31초 블로킹돼
     * "월드 저장 중에 팅긴다"로 보였다. 시그널링 WS 닫기와 kwik 의 연결별 종료 핸드셰이크가
     * 각각 네트워크 대기를 하기 때문이고, 그건 게임 종료를 기다릴 이유가 없는 일이다.
     * <p>
     * 어느 단계가 느린지 알 수 있게 단계별 소요를 남긴다 — 추측으로 고치지 않으려면 필요하다.
     */
    public void close() {
        if (!running.compareAndSet(true, false)) return;
        WebSocketClient l = lobby;
        ServerConnector s = server;
        QuicIce agent = ice;

        Thread t = new Thread(() -> {
            long t0 = System.currentTimeMillis();
            if (l != null) {
                l.send("{\"bye\":true}"); // 방을 닫는다고 서버에 알린다 — 접속자 기록이 "진행 중"으로 남지 않게
                l.close();
            }
            long tLobby = System.currentTimeMillis();
            // 연결을 먼저 우리가 닫는다(기다리지 않는 close). 이러면 아래 server.close() 의
            // waitForAllConnectionsToClose 가 기다릴 대상이 없어 바로 지나간다.
            for (QuicConnection c : live) {
                try { c.close(); } catch (Exception ignored) {}
            }
            live.clear();
            // kwik 의 server.close() 는 넘겨준 소켓을 닫는다 — 그 뒤엔 중계 자리 반환 요청(수명 0 Refresh)이 못 나가 서버에 수명(300초)만큼 남았고,
            // 방을 연달아 열고 닫으면 계정당 한도(8)를 채워 같은 계정의 접속이 486 으로 막혔다. 소켓을 닫기 전에 반환한다.
            if (agent != null) agent.releaseTurn();
            if (s != null) s.close();
            long tServer = System.currentTimeMillis();
            if (agent != null) agent.close();
            long tIce = System.currentTimeMillis();
            worker.shutdownNow();
            watchdog.shutdownNow();
            LOG.debug("[quic-host] stopped — 랑데부 {}ms, QUIC 서버 {}ms, ICE {}ms, 합계 {}ms",
                    tLobby - t0, tServer - tLobby, tIce - tServer,
                    System.currentTimeMillis() - t0);
        }, "quic-host-close");
        t.setDaemon(true); // 게임이 먼저 끝나면 같이 사라져도 된다 — 소켓은 OS 가 정리한다
        t.start();
    }

    // ── 랑데부: 서버가 맺어 주는 접속자 ────────────────────────────────────────

    /**
     * 랑데부 서버에 방장으로 붙는다. 접속자가 오면 서버가 {@code join}(서버가 정한 sid)을 보내고,
     * 그 접속자가 보낸 후보는 sid 를 붙여 여기로만 온다. 우리가 sid 를 붙여 보낸 것은 그 접속자에게만
     * 간다(서버 rendezvous.go). 예전 VILLAS 로비·페어 세션은 아무나 들어와 가짜 지문·후보를 넣거나
     * 남의 후보(IP)를 엿볼 수 있었다.
     */
    private void openLobby() throws Exception {
        // 토큰은 붙을 때마다 다시 받는다 — 방이 토큰 수명(12시간)보다 오래 열려 있어도 재접속이 막히지 않게
        // (ensureToken 은 남은 시간이 넉넉하면 네트워크 없이 그대로 준다).
        String token = hooks.authToken();
        String info = hooks.clientInfo();
        WebSocketClient ws = new WebSocketClient(signalingUrl + "/rv/" + roomId + "/host?key=" + hostKey
                + (token != null ? "&token=" + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8) : "")
                + (info.isEmpty() ? "" : "&" + info)) {
            @Override public void onConnected() {
                lobbyUpSince = System.currentTimeMillis(); // 백오프는 여기서 되돌리지 않는다 — 붙자마자 서버가 끊는 경우(제한·거절)에 1초 간격 재접속이 반복되지 않게
                if (signalingDown) { // 끊겼다고 알린 뒤 다시 붙었다
                    signalingDown = false;
                    hooks.onSignaling(true, null);
                }
                pushRoomInfo();   // 서버가 재시작됐거나 다시 붙은 경우를 위해 방 설정과 지금 접속자를 다시 알린다
                pushPeers();
                LOG.debug("[quic-host] 랑데부 연결됨");
            }
            @Override public void onMessage(String type, String json) {
                handleRendezvous(json);
            }
            @Override public void onDisconnected() {
                if (lobbyUpSince != 0 && System.currentTimeMillis() - lobbyUpSince >= 20_000) backoffMs = INITIAL_BACKOFF_MS; // 한참 붙어 있다 끊긴 것만 다시 짧게
                lobbyUpSince = 0;
                scheduleLobbyReconnect();
            }
            /** 서버가 9초마다 ping 을 보낸다 — 30초 동안 아무것도 안 오면 TCP 만 살아 있는 끊긴 연결(와이파이 전환·절전 복귀 등)이다. 끊어서 다시 붙는다. */
            @Override protected int readIdleTimeoutMs() {
                return 30_000;
            }
        };
        lobby = ws;
        ws.connect();
    }

    /**
     * 랑데부가 끊기면 다시 붙는다(같은 key 라 방 코드를 되찾는다). <b>이게 없으면 시그널링이 한 번 끊긴 뒤로 조인 감지가 영구히
     * 멈춰</b> 방장은 방이 열려 있다고 믿는데 아무도 못 들어오는 상태가 된다(예전 WebRTC 호스트도
     * 같은 이유로 백오프 재접속을 갖고 있었다).
     */
    private volatile boolean signalingDown;

    /** 재접속이 실패했다 — 방장에게 한 번만 알린다. 서버가 거절한 경우(401·403·426)는 이유를 같이 준다. */
    private void notifySignalingDown(String message) {
        if (signalingDown) return;
        signalingDown = true;
        String code = kfc.udp.core.Reject.code(message);
        String reason = code != null ? "reject:" + code + ":" + kfc.udp.core.Reject.untilSec(message) // 서버가 사유를 알려 줬다(제재·정책 위반)
                : message.contains(" 426") ? "426" : message.contains(" 403") ? "403" : message.contains(" 401") ? "401" : "net";
        hooks.onSignaling(false, reason);
    }

    private void scheduleLobbyReconnect() {
        if (!running.get()) return;
        long delay = backoffMs;
        backoffMs = Math.min(backoffMs * 2, MAX_BACKOFF_MS);
        worker.execute(() -> {
            try { Thread.sleep(delay); } catch (InterruptedException e) { return; }
            if (!running.get()) return;
            try {
                LOG.info("[quic-host] 랑데부 재접속 시도");
                openLobby();
            } catch (Exception e) {
                LOG.warn("[quic-host] 랑데부 재접속 실패: {}", e.getMessage());
                if (String.valueOf(e.getMessage()).contains(" 401")) hooks.authRejected(); // 거절된 토큰을 다음 재접속에 다시 내지 않게
                notifySignalingDown(String.valueOf(e.getMessage())); // 첫 재접속이 실패하면 방장에게 알린다(잠깐 끊겼다 바로 붙는 경우는 조용히)
                scheduleLobbyReconnect();
            }
        });
    }

    /** 방 설정을 서버의 호스트 로그에 알린다 — 열 때, 설정이 바뀔 때, 랑데부에 다시 붙을 때. 값이 같으면 서버가 무시한다. */
    // ── 방장 기록 — 사건마다 앞 기록의 해시를 이은 체인으로 일어나는 즉시 보낸다(HostEventLog). 서버에 도착한 기록은 나중에 고칠 수 없고, 빠지거나 끼면 체인이 끊긴다.
    private final Object hostLogLock = new Object();
    private final String hostLogSession = Long.toHexString(new java.security.SecureRandom().nextLong() & 0xffffffffffffL);
    private long hostLogSeq = 0;
    private String hostLogPrev = "";
    private final java.util.ArrayDeque<String> hostLogPending = new java.util.ArrayDeque<>(); // 연결이 끊긴 동안 쌓아 두는 이미 이어 붙인 메시지(최대 200)

    private static String sha256Hex(String s) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte x : d) hex.append(String.format("%02x", x));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public void sendHostLog(String evJson) {
        if (evJson == null || evJson.length() > 4096) return;
        String msg;
        synchronized (hostLogLock) {
            long n = ++hostLogSeq;
            String h = sha256Hex(hostLogPrev + "|" + n + "|" + evJson);
            com.google.gson.JsonObject m = new com.google.gson.JsonObject();
            m.addProperty("s", hostLogSession);
            m.addProperty("n", n);
            m.addProperty("p", hostLogPrev);
            m.addProperty("e", evJson); // 문자열 그대로 — 서버가 같은 바이트로 해시를 다시 계산한다
            m.addProperty("h", h);
            hostLogPrev = h;
            com.google.gson.JsonObject wrap = new com.google.gson.JsonObject();
            wrap.add("hostlog", m);
            msg = wrap.toString();
            WebSocketClient ws = lobby;
            if (ws == null) {
                if (hostLogPending.size() >= 200) hostLogPending.pollFirst();
                hostLogPending.addLast(msg);
                return;
            }
            flushHostLogLocked(ws);
            ws.send(msg);
        }
    }

    private void flushHostLogLocked(WebSocketClient ws) {
        String q;
        while ((q = hostLogPending.pollFirst()) != null) ws.send(q);
    }

    public void pushRoomInfo() {
        String info = hooks.roomInfo();
        WebSocketClient ws = lobby;
        synchronized (hostLogLock) {
            if (ws != null) flushHostLogLocked(ws); // 끊긴 동안 쌓인 기록을 (다시 붙으면) 순서대로 보낸다
        }
        if (ws != null && !info.isEmpty()) ws.send("{\"room\":" + info + "}");
        pushAcl(); // 서버가 재시작됐거나 다시 붙었을 때도 밴·허용 목록을 다시 알린다
    }

    /** 방장의 밴·허용 목록을 서버에 알린다 — 서버가 밴당한 계정에게 방장 주소를 아예 보여 주지 않는다. */
    public void pushAcl() {
        String acl = hooks.roomAcl();
        WebSocketClient ws = lobby;
        if (ws != null && !acl.isEmpty()) ws.send("{\"acl\":" + acl + "}");
    }

    private void sendPeer(String sid, boolean up, boolean relay) {
        WebSocketClient ws = lobby;
        if (ws != null) ws.send("{\"peer\":{\"sid\":\"" + sid + "\",\"up\":" + up + ",\"relay\":" + relay + "}}");
    }

    /** 랑데부에 (다시) 붙으면 지금 접속해 있는 사람 전원을 알린다 — 끊긴 사이의 입·퇴장을 서버가 놓쳤을 수 있다. */
    private void pushPeers() {
        WebSocketClient ws = lobby;
        if (ws == null || connSid.isEmpty()) return;
        StringBuilder sb = new StringBuilder("{\"peers\":[");
        for (Map.Entry<QuicConnection, String> e : connSid.entrySet()) {
            if (sb.charAt(sb.length() - 1) != '[') sb.append(',');
            sb.append("{\"sid\":\"").append(e.getValue()).append("\",\"relay\":")
                    .append(Boolean.TRUE.equals(connRelay.get(e.getKey()))).append('}');
        }
        ws.send(sb.append("]}").toString());
    }

    /** 서버가 보낸 것: join(새 접속자) / leave(접속자가 떠남) / sid 가 붙은 후보. */
    private void handleRendezvous(String json) {
        if (json.startsWith("{\"notice\":")) { // 서버가 직접 만든 안내 — 접속자가 보낸 문자열 안에 같은 키가 섞여도 속지 않게 맨 앞만 본다
            hooks.onServerNotice(SignalingMsg.field(json, "notice"));
            return;
        }
        String cq = SignalingMsg.object(json, "chatquery");
        if (cq != null) {
            answerChatQuery(cq);
            return;
        }
        String sq = SignalingMsg.object(json, "signquery");
        if (sq != null) {
            answerSignQuery(sq, false);
            return;
        }
        String bq = SignalingMsg.object(json, "bookquery");
        if (bq != null) {
            answerSignQuery(bq, true);
            return;
        }
        String join = SignalingMsg.object(json, "join");
        if (join != null) {
            onJoin(join);
            return;
        }
        String leave = SignalingMsg.object(json, "leave");
        if (leave != null) {
            String sid = SignalingMsg.field(leave, "sid");
            if (sid != null) {
                joiners.remove(sid);
                java.util.concurrent.Future<?> f = negotiations.remove(sid);
                if (f != null) f.cancel(true); // punch 는 인터럽트되면 멈춘다
            }
            return;
        }
        String cand = SignalingMsg.object(json, "candidate");
        String sid = SignalingMsg.field(json, "sid");
        if (cand == null || sid == null) return;
        List<QuicIce.Candidate> theirs = joiners.get(sid);
        QuicIce agent = ice;
        if (theirs == null || agent == null) return;
        QuicIce.Candidate c = QuicIce.Candidate.parse(SignalingMsg.field(cand, "spd"));
        // 접속자 한 명당 상한 — 넘치는 건 버린다(Candidate.parse 주석: 반사 공격 방지).
        if (c != null && !theirs.contains(c) && theirs.size() < QuicIce.Candidate.MAX_PER_PEER) {
            agent.addRemote(c);
            theirs.add(c);
        }
    }

    /**
     * 서버가 신고 교차 확인으로 같은 시간대 채팅을 묻는다 — 신고자가 보낸 채팅과 맞춰 보려는 것이다. 평소엔 아무것도 안 보내고,
     * 신고가 접수된 그 방·그 시간대만 답한다. 시간대는 최대 10분으로 자른다.
     */
    private void answerChatQuery(String cq) {
        String id = SignalingMsg.field(cq, "id");
        if (id == null || !id.matches("[0-9a-z]{1,32}")) return;
        long from, to;
        try {
            from = Long.parseLong(SignalingMsg.field(cq, "from"));
            to = Long.parseLong(SignalingMsg.field(cq, "to"));
        } catch (RuntimeException e) {
            return;
        }
        if (to < from || to - from > 10 * 60_000L) return;
        long now = System.currentTimeMillis();
        if (now - chatAnswerWindow > 60_000) {
            chatAnswerWindow = now;
            chatAnswers.set(0);
        }
        if (chatAnswers.incrementAndGet() > 6) return; // 서버가 분당 몇 번이고 물어 채팅을 퍼 가지 못하게
        worker.execute(() -> {
            String lines = hooks.chatWindow(from, to, roomId); // 이 방에서 받은 채팅만
            WebSocketClient ws = lobby;
            if (ws != null) ws.send("{\"chatreply\":{\"id\":\"" + id + "\",\"lines\":" + lines + "}}");
        });
    }

    /**
     * 서버가 신고 교차 확인으로 간판 위치를 물어 온다 — 신고자가 올린 간판 글과 이 PC의 월드를 맞춰 보려는 것이다. 평소엔 아무것도 안 보내고, 신고가 접수된 그 방만 답한다.
     * 분당 6번까지, 위치는 200개까지, 로드된 청크만 읽는다(청크를 새로 불러오지 않는다).
     */
    private void answerSignQuery(String sq, boolean books) {
        com.google.gson.JsonObject o;
        String id;
        com.google.gson.JsonArray items;
        try {
            o = com.google.gson.JsonParser.parseString(sq).getAsJsonObject();
            id = o.get("id").getAsString();
            items = o.getAsJsonArray("items");
        } catch (RuntimeException e) {
            return;
        }
        if (id == null || !id.matches("[0-9a-z]{1,32}") || items == null || items.size() == 0 || items.size() > 200) return;
        long now = System.currentTimeMillis();
        if (now - signAnswerWindow > 60_000) {
            signAnswerWindow = now;
            signAnswers.set(0);
        }
        if (signAnswers.incrementAndGet() > 6) return;
        final String qid = id;
        worker.execute(() -> {
            com.google.gson.JsonArray ans = books ? hooks.bookHashes(items) : hooks.signTexts(items);
            WebSocketClient ws = lobby;
            if (ws != null) {
                com.google.gson.JsonObject reply = new com.google.gson.JsonObject();
                reply.addProperty("id", qid);
                reply.add("items", ans);
                com.google.gson.JsonObject msg = new com.google.gson.JsonObject();
                msg.add(books ? "bookreply" : "signreply", reply);
                ws.send(msg.toString());
            }
        });
    }

    private void onJoin(String join) {
        String sid = SignalingMsg.field(join, "sid");
        // sid 는 서버가 만들지만 우리 쪽 맵 키로 쓰므로 형식은 확인한다(16 hex).
        if (sid == null || !sid.matches("[0-9a-f]{16}")) return;
        // 입장 전 확인(RoomMembersProbe) — 연결하지 않고 지금 접속자 해시만 알려주고 끝.
        if ("true".equals(SignalingMsg.field(join, "probe"))) {
            send(sid, SignalingMsg.description("members", hooks.onlinePlayerHashes(roomId)));
            return;
        }
        // relay=true: 접속자가 이미 「중계 통신 강제」를 켠 상태다. 그러면 방장도 곧장 중계로 간다 —
        // 접속자는 어차피 자기 allocation 밖으로만 보내므로, 방장이 host/srflx 후보를 내놓고
        // 직결부터 시도해 봐도 그 경로는 성립하지 않는다. 그 헛된 왕복이 접속 지연으로 남는다.
        // (예전 WebRTC 호스트도 같은 신호를 보고 clientRelayForced 로 판단했다.)
        final boolean clientRelayForced = "true".equals(SignalingMsg.field(join, "relay"));
        // IP는 로그에 남기지 않는다 — 방장이 로그를 공유하면 접속자 IP가 박제된다. sid로 충분.
        LOG.debug("[quic-host] join detected sid={} clientRelayForced={}", sid, clientRelayForced);
        // 동시 협상 상한 — 협상 하나가 최대 PUNCH_MS 동안 체크를 보내므로, 가짜 접속을 잔뜩 만들면
        // 그 수만큼 증폭된다(서버도 방·IP 단위로 막지만 한 겹 더). 성공한 협상은 1초 안에 끝나
        // 자리를 돌려준다. 넘치면 접속자가 재시도하면 된다.
        // 후보 목록은 <b>지금</b> 만든다 — 이 접속자의 후보가 바로 뒤이어 같은 연결로 들어온다.
        List<QuicIce.Candidate> theirs = new java.util.concurrent.CopyOnWriteArrayList<>();
        joiners.put(sid, theirs);
        // 협상 자리는 일하는 스레드에서 얻는다(이 메서드는 랑데부 수신 스레드다 — 여기서 기다리면 다른 메시지가 막힌다). 자리가 다 찼어도 몇 초는 기다린다:
        // 예전엔 곧바로 버려서 접속자가 15초 뒤에 이유 모를 "방장이 응답하지 않습니다"만 봤다.
        negotiations.put(sid, worker.submit(() -> {
            boolean got = false;
            try {
                got = negotiating.tryAcquire(NEGOTIATE_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (!got) {
                    LOG.warn("[quic-host] 동시 협상이 너무 많다 — sid={} 에게 바쁘다고 알린다", sid);
                    send(sid, SignalingMsg.description(MSG_BUSY, ""));
                    return;
                }
                negotiate(sid, clientRelayForced, theirs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                QuicIce agent = ice;
                if (agent != null) agent.removeRemote(theirs); // 후보 목록이 접속이 쌓일수록 불어나 체크가 끝없이 늘지 않게
                joiners.remove(sid);
                negotiations.remove(sid);
                if (got) negotiating.release();
            }
        }));
    }

    /** 이 접속자에게만 간다 — 서버가 sid 로 라우팅한다. */
    private void send(String sid, String msg) {
        WebSocketClient ws = lobby;
        if (ws != null) ws.send("{\"sid\":\"" + sid + "\"," + msg.substring(1));
    }

    /**
     * 지문·후보를 보내고 홀을 뚫는다. {@code theirs} 는 이 접속자의 후보만 모인 목록이다 — 소켓과
     * ICE 는 접속자 전원이 공유하므로, 뚫을 때는 반드시 자기 후보로만 판정해야 한다(QuicIce 의
     * responsive 주석). 후보는 트리클로 채워진다(handleRendezvous).
     */
    private void negotiate(String sid, boolean clientRelayForced, List<QuicIce.Candidate> theirs) {
        QuicIce agent = ice;
        if (agent == null) return;
        // 「중계 통신 강제」를 이 접속자를 맞이하는 지금 읽는다 — 방을 연 뒤 체크박스를 켜도
        // 다음 접속자부터 먹어야 한다(HostHooks.relayOnlyNow 주석).
        //
        // 접속자가 켜 놓은 것과 내가 켠 것은 <b>역할이 다르다</b>:
        //  - 내가 켰으면 내 트래픽이 내 allocation 을 거쳐야 한다(= relayNow, 내 IP 를 숨긴다).
        //  - 접속자가 켰으면 내 트래픽은 그대로 보내도 되고, 대신 <b>내 host 후보를 알리지 않는다</b>
        //    (사설 IP 는 상대의 allocation 에서 절대 닿을 수 없어 헛된 왕복만 된다).
        // 둘을 OR 로 묶어 방장까지 중계로 밀었더니 relay→relay 2홉이 되어 오히려 느려졌다
        // (실측 622ms → 7878ms). 그래서 분리한다.
        final boolean relayNow = hooks.relayOnlyNow();
        List<QuicIce.Candidate> mine = QuicIce.advertised(agent.withCurrentRelay(candidates), relayNow, clientRelayForced);
        if (mine.isEmpty()) {
            // 중계 강제인데 relay 후보가 없다(중계 계정을 못 받음 — 정품 인증 안 된 계정 등). 실주소를 대신
            // 내놓을 수는 없으니 접속자에게 바로 알린다. 예전엔 후보 0개로 접속자가 30초를 기다리다 실패했다.
            LOG.warn("[quic-host] 중계 통신 강제인데 중계 서버를 못 쓴다(중계 계정 없음) — sid={} 를 받을 수 없다", sid);
            send(sid, SignalingMsg.description(MSG_NO_RELAY, ""));
            return;
        }
        try {
            // 지문 뒤에 표를 붙여 보낸다 — 이 접속자에게만 간다(서버가 sid 로 라우팅). 접속자는 지문으로 방장
            // 인증서를, 표로 자기가 협상한 사람임을 보인다.
            send(sid, SignalingMsg.description(MSG_ANSWER, fingerprint + " " + newTicket(sid)));
            // 중계 강제면 relay 후보만 알려줘 접속자가 우리 실주소를 아예 모르게 한다.
            for (QuicIce.Candidate c : mine) {
                send(sid, SignalingMsg.candidate(c.line(), "0"));
            }
            // ownLoop=false — ServerConnector 가 이미 수신 루프를 돌리고 있다(클래스 주석).
            QuicIce.Candidate picked = agent.punch(theirs, PUNCH_MS, false, relayNow);
            // 통신방식 기록은 여기서 하지 않는다 — QUIC 연결이 실제로 성립한 주소로 판정한다
            // (createConnection 주석). punch 가 실패해도 접속자는 자기 쪽 경로로 붙을 수 있다.
            LOG.debug("[quic-host] punch 종료 sid={} 결과={}", sid,
                    picked != null ? picked.type() : "없음(접속자 쪽 경로로 붙을 수 있다)");
        } catch (Exception e) {
            LOG.warn("[quic-host] 협상 실패 sid={}: {}", sid, e.getMessage());
        }
    }

    /**
     * 이 주소가 우리 TURN 서버인지 — 그러면 중계를 거쳐 온 것이다.
     * 주소로 판정하므로 punch 결과와 무관하게 항상 맞는다.
     */
    private boolean isRelayAddress(String ip) {
        if (turnUrl == null) return false;
        java.net.InetSocketAddress turn = TurnAllocation.parseUrl(turnUrl);
        if (turn == null || turn.getAddress() == null) return false;
        return turn.getAddress().getHostAddress().equals(ip);
    }

    // ── 들어온 QUIC 스트림 → LAN 포트 ────────────────────────────────────────

    /**
     * kwik 은 이 값들을 안 정해 주면 경고를 남기고 기본 설정으로 넘어간다
     * ({@code ServerConnectionImpl.configure}). 값 자체는 기본 설정과 같게 두되 명시해서
     * <b>의도한 값</b>임을 남긴다 — merge() 가 여기 최소치로 버퍼를 끌어올리므로, 잘못 적으면
     * 흐름 제어가 조용히 좁아진다.
     */
    private final class TunnelFactory implements ApplicationProtocolConnectionFactory {
        /** 마크는 접속자당 TCP 연결 하나 = 스트림 하나지만, 재접속 중 겹칠 수 있어 여유를 둔다(16). 접속자 한 명이
         *  스트림으로 스레드·마크 서버 연결을 무한정 만들지 못하게 상한을 둔다. */
        @Override public int maxConcurrentPeerInitiatedBidirectionalStreams() { return 16; }
        /** 단방향 스트림은 쓰지 않는다. */
        @Override public int maxConcurrentPeerInitiatedUnidirectionalStreams() { return 0; }
        /** 접속자→방장 방향 흐름 제어 하한. 기본 설정(1MB)과 같게 둔다. */
        @Override public int minBidirectionalStreamReceiverBufferSize() { return 1_000_000; }

        @Override public ApplicationProtocolConnection createConnection(String protocol, QuicConnection conn) {
            // 상대 주소는 여기서만 얻을 수 있다. QuicConnection 자체에는 접근자가 없고
            // ServerConnection 이 그걸 가지고 있다 — kwik 이 넘겨주는 객체가 그 구현이다.
            final java.net.InetSocketAddress peerAddr = (conn instanceof ServerConnection sc)
                    ? sc.getInitialRemoteAddress() : null;
            final String peerIp = peerAddr != null ? peerAddr.getAddress().getHostAddress() : null;
            // 이 접속자의 출처가 우리 중계(TURN) 서버 주소인가 — 접속자가 자기 allocation 으로 붙으면 방장에게는 전원이 같은 중계 주소로 보인다.
            final boolean relaySource = peerIp != null && isRelayAddress(peerIp);
            // 주소별 제한의 키. 중계 출처는 한 주소에 여러 명이 묶이므로 상대 포트까지 넣고(안 그러면 한 명의 폭주가 중계 접속자 전원을 막고
            // IP 밴이 중계 접속자 전체를 밴한다), IPv6 는 /64 로 묶는다(한 사람이 /64 안의 주소를 바꿔 가며 상한을 피하지 못하게).
            final String capKey = peerAddr == null ? null : capKey(peerAddr, relaySource);
            // 퍼붓다 끊긴 주소는 한동안 받지 않고, 한 주소의 동시 연결 수도 제한한다 — 둘 다 조용히 끊는다(IP 는 로그에 안 남긴다).
            if (capKey != null) {
                long nowMs = System.currentTimeMillis();
                denied.values().removeIf(exp -> exp < nowMs);
                if (denied.containsKey(capKey)) {
                    LOG.debug("[quic-host] 거절: 퍼붓다 끊긴 주소");
                    conn.close();
                    return new ApplicationProtocolConnection() {};
                }
                if (connsPerIp.merge(capKey, 1, Integer::sum) > MAX_CONN_PER_IP) {
                    decrement(connsPerIp, capKey); // 이 연결은 세지 않는다
                    LOG.debug("[quic-host] 거절: 한 주소의 동시 연결 상한");
                    conn.close();
                    return new ApplicationProtocolConnection() {};
                }
            }
            final java.util.concurrent.atomic.AtomicBoolean counted = new java.util.concurrent.atomic.AtomicBoolean(capKey != null);
            // 표를 낼 때까지의 "인증 전 슬롯" — <b>연결 하나가 하나</b>(스트림마다 잡으면 스트림 16개를 열어 두는 것만으로 전체 32개를 막을 수 있었다)이고,
            // 3초 안에 표를 못 내면 연결째 끊는다. 슬롯은 표를 내거나 연결이 닫히면 바로 돌려준다.
            boolean slot = unauth.tryAcquire();
            if (slot && capKey != null && unauthPerIp.merge(capKey, 1, Integer::sum) > MAX_UNAUTH_PER_IP) {
                decrement(unauthPerIp, capKey);
                unauth.release();
                slot = false;
            }
            if (!slot) {
                if (counted.compareAndSet(true, false)) decrement(connsPerIp, capKey);
                LOG.debug("[quic-host] 거절: 인증 전 연결 슬롯이 없다");
                conn.close();
                return new ApplicationProtocolConnection() {};
            }
            // 이 연결이 확인받은 표(hex) — 첫 스트림이 정한다. 이후 스트림은 같은 표로 시작해야 한다.
            final java.util.concurrent.atomic.AtomicReference<String> authed = new java.util.concurrent.atomic.AtomicReference<>();
            final java.util.concurrent.atomic.AtomicBoolean unauthHeld = new java.util.concurrent.atomic.AtomicBoolean(true);
            final Runnable releaseUnauth = () -> {
                if (unauthHeld.compareAndSet(true, false)) {
                    unauth.release();
                    if (capKey != null) decrement(unauthPerIp, capKey);
                }
            };
            java.util.concurrent.ScheduledFuture<?> killTimer;
            try {
                killTimer = watchdog.schedule(() -> {
                    if (authed.get() == null) conn.close(); // 표를 못 냈다 — kwik 스트림 읽기엔 시간 제한이 없어 연결을 닫아 깨운다
                    releaseUnauth.run();
                }, TICKET_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.RejectedExecutionException e) { // 방을 닫는 중
                releaseUnauth.run();
                if (counted.compareAndSet(true, false)) decrement(connsPerIp, capKey);
                conn.close();
                return new ApplicationProtocolConnection() {};
            }
            final java.util.concurrent.ScheduledFuture<?> kill = killTimer;
            final Runnable onAuthed = () -> {
                kill.cancel(false);
                releaseUnauth.run();
            };
            live.add(conn);
            conn.setConnectionListener(event -> {
                live.remove(conn);
                connRelay.remove(conn);
                throttles.remove(conn);
                kill.cancel(false);
                releaseUnauth.run();
                if (counted.compareAndSet(true, false)) decrement(connsPerIp, capKey);
                String sid = connSid.remove(conn);
                if (sid != null) sendPeer(sid, false, false);
            });
            if (peerIp == null) {
                LOG.warn("[quic-host] 상대 주소를 못 잡았다 — 이 세션엔 IP 밴이 적용되지 않는다");
            } else {
                // 직결/중계는 <b>QUIC 이 실제로 어디서 왔는지</b>로 판정한다.
                // 예전에는 방장 쪽 punch 결과를 썼는데, punch 는 "방장→접속자" 방향 검증이라
                // VPN 뒤 접속자처럼 방장이 그쪽 후보에 못 닿으면 null 이 됐다. 그러면 접속자는
                // 자기 쪽에서 경로를 찾아 멀쩡히 붙었는데도 참여 메시지에 통신방식이 안 붙었다.
                // 출처 주소는 연결이 성립한 이상 항상 있고, 그게 곧 사실이다.
                // 예전 {@code WebRtcStats} 규칙 그대로: <b>양쪽 중 하나라도 relay 면 중계</b>다.
                // 출처 주소만 보면 "방장이 자기 allocation 으로 내보내는" 방향을 놓쳐서, 중계
                // 강제인 방인데도 직결로 표시된다.
                QuicIce agent = ice;
                boolean relayed = isRelayAddress(peerIp)
                        || (agent != null && agent.sendsViaRelayTo(peerAddr));
                hooks.registerConnectionType(peerIp, relayed);
                connRelay.put(conn, relayed);
                dropIfGone(conn);

                // 2초 뒤 한 번 다시 본다. 우리 쪽 채널 바인딩은 punch 와 나란히 돌아서 연결이
                // 먼저 성립할 수 있고, 그러면 위에서 직결로 읽힌다. 예전 WebRTC 구현도 같은
                // 이유로 2초 뒤 재확인해서 값을 고쳤다.
                if (!relayed) {
                    worker.execute(() -> {
                        try { Thread.sleep(2_000); } catch (InterruptedException e) { return; }
                        QuicIce a2 = ice;
                        if (a2 != null && a2.sendsViaRelayTo(peerAddr)) {
                            LOG.debug("[quic-host] 통신방식 정정: 직결 → 중계");
                            hooks.registerConnectionType(peerIp, true);
                            connRelay.put(conn, true);
                            dropIfGone(conn);
                            String sid = connSid.get(conn);
                            if (sid != null) sendPeer(sid, true, true);
                        }
                    });
                }
            }
            // acceptPeerInitiatedStream 이 default 메서드라 함수형 인터페이스가 아니다 — 익명 클래스로.
            return new ApplicationProtocolConnection() {
                @Override public void acceptPeerInitiatedStream(QuicStream stream) {
                    worker.execute(() -> bridge(stream, peerIp, capKey, relaySource, conn, authed, onAuthed));
                }
            };
        }
    }

    /** 주소별 제한의 키 — {@code relaySource} 면 "주소:포트", 아니면 IPv4 는 주소 그대로, IPv6 는 앞 64비트(/64). */
    private static String capKey(InetSocketAddress a, boolean relaySource) {
        byte[] b = a.getAddress().getAddress();
        String ip = b.length == 16 ? java.util.HexFormat.of().formatHex(b, 0, 8) : a.getAddress().getHostAddress();
        return relaySource ? ip + ":" + a.getPort() : ip;
    }

    private static void decrement(Map<String, Integer> m, String key) {
        if (key != null) m.compute(key, (k, v) -> v == null || v <= 1 ? null : v - 1);
    }

    /** 연결이 이미 닫혔는데 뒤늦게 맵에 넣었으면(리스너가 먼저 지나갔다) 바로 뺀다 — 안 그러면 QuicConnection 참조가 영영 남는다. */
    private void dropIfGone(QuicConnection conn) {
        if (!live.contains(conn)) {
            connSid.remove(conn);
            connRelay.remove(conn);
            throttles.remove(conn);
        }
    }

    private String newTicket(String sid) {
        long now = System.currentTimeMillis();
        tickets.values().removeIf(exp -> exp < now); // 만료된 표를 치운다
        ticketSid.keySet().retainAll(tickets.keySet());
        byte[] b = new byte[TICKET_BYTES];
        RNG.nextBytes(b);
        String hex = java.util.HexFormat.of().formatHex(b);
        tickets.put(hex, now + TICKET_TTL_MS);
        ticketSid.put(hex, sid);
        return hex;
    }

    /** 표를 <b>한 번만</b> 쓰게 꺼낸다 — 있고 만료 전이면 그 표를 받은 접속자의 sid, 아니면 null. */
    private String takeTicket(String hex) {
        Long exp = tickets.remove(hex);
        String sid = ticketSid.remove(hex);
        return exp != null && exp >= System.currentTimeMillis() ? sid : null;
    }

    /**
     * 스트림 맨 앞 접속 표를 읽어 확인한다({@link #tickets} 주석). 이 연결의 <b>첫</b> 스트림이면 표를 소진해 연결을
     * 확인 상태로 만들고, 이후 스트림은 같은 표로 시작하는지만 본다. 틀리거나 시간 안에 안 오면 연결째 닫는다.
     *
     * @return 통과하면 true — 이때 스트림 입력은 표 16바이트를 소비한 상태다
     */
    private boolean admit(QuicStream stream, QuicConnection conn, java.util.concurrent.atomic.AtomicReference<String> authed, Runnable onAuthed) {
        try {
            byte[] t = stream.getInputStream().readNBytes(TICKET_BYTES);
            boolean ok = false;
            String sid = null;
            if (t.length == TICKET_BYTES) {
                String hex = java.util.HexFormat.of().formatHex(t);
                synchronized (authed) { // 첫 스트림 둘이 동시에 와도 한 번만 소진한다
                    String cur = authed.get();
                    ok = cur != null ? cur.equals(hex) : (sid = takeTicket(hex)) != null && authed.compareAndSet(null, hex);
                }
            }
            if (ok && sid != null) { // 이 연결의 첫 스트림 — 이제 어느 접속자인지 안다
                onAuthed.run(); // 인증 전 슬롯을 돌려주고 3초 감시를 끈다
                connSid.put(conn, sid);
                dropIfGone(conn);
                sendPeer(sid, true, Boolean.TRUE.equals(connRelay.get(conn)));
            }
            if (!ok) {
                // 불청객이 로그를 도배하지 못하게 10초에 한 번만. 상대 주소는 남기지 않는다.
                long now = System.currentTimeMillis();
                if (now - lastRogueLog > 10_000) {
                    lastRogueLog = now;
                    LOG.warn("[quic-host] 접속 표가 없거나 틀린 연결을 끊는다");
                }
                conn.close();
            }
            return ok;
        } catch (IOException e) {
            LOG.debug("[quic-host] 표를 읽다 연결이 닫혔다: {}", e.getMessage());
            return false; // 시간 안에 표가 안 와서 연결이 닫혔다
        }
    }

    private void bridge(QuicStream stream, String peerIp, String capKey, boolean relaySource, QuicConnection conn,
                        java.util.concurrent.atomic.AtomicReference<String> authed, Runnable onAuthed) {
        LOG.debug("[quic-host] 스트림이 왔다 — 표를 확인한다");
        if (!admit(stream, conn, authed, onAuthed)) {
            LOG.debug("[quic-host] 표 확인 실패");
            return;
        }
        if (peerIp != null && !relaySource && ice != null) ice.markKnown(peerIp); // 표를 낸 진짜 접속자 — 홍수 방어 중에도 받는다
        try {
            Socket tcp = new Socket();
            tcp.setTcpNoDelay(true);
            tcp.connect(new InetSocketAddress(targetHost, targetPort), DIAL_TIMEOUT_MS);
            // 터널을 지나면 모든 접속자가 127.0.0.1 로 보이므로, IP 밴이 먹으려면 이 매핑이 필요하다
            // (P2PBanManager 클래스 주석). 포트는 통합 서버 쪽에서 보이는 그 포트다.
            int tunnelPort = tcp.getLocalPort();
            // 중계 출처(전원이 우리 TURN 서버 주소로 보인다)는 매핑하지 않는다 — 그 주소로 IP 밴을 걸면 중계 접속자 전체가 밴되고,
            // 반대로 밴된 사람이 중계로 붙어 피해 간다. 그런 접속자는 UUID 밴으로 다룬다.
            LOG.debug("[quic-host] 터널 포트 {} — 접속자 주소 {}, 중계 출처 {}", tunnelPort, peerIp != null ? "있음" : "없음", relaySource); // IP 는 남기지 않는다
            if (peerIp != null && !relaySource) hooks.registerTunnelPort(tunnelPort, peerIp);
            hooks.registerTunnelType(tunnelPort, () -> connRelay.get(conn)); // 중계 출처도 통신 방식은 표시한다(IP 매핑과 별개)
            // 접속자 → 방장 방향에 속도 상한을 건다(QuicPump.Throttle). 연결 하나의 스트림이 한 상한을 같이 쓴다.
            QuicPump.Throttle up = throttles.computeIfAbsent(conn, c -> new QuicPump.Throttle(UP_RATE, UP_BURST, UP_MAX_BLOCKED_MS, () -> {
                if (capKey != null) denied.put(capKey, System.currentTimeMillis() + DENY_MS);
                LOG.warn("[quic-host] 접속자가 터널로 트래픽을 퍼붓는다 — 연결을 끊고 {}분간 그 주소를 받지 않는다", DENY_MS / 60_000);
                conn.close();
            }));
            dropIfGone(conn);
            QuicPump.wire(tcp, stream.getInputStream(), stream.getOutputStream(), "host",
                    () -> hooks.unregisterTunnelPort(tunnelPort), up);
        } catch (IOException e) {
            LOG.warn("[quic-host] target dial 실패 {}:{} — {}", targetHost, targetPort, e.getMessage());
            try { stream.getOutputStream().close(); } catch (IOException ignored) {}
        }
    }
}
