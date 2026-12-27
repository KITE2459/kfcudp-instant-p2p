package kfc.udp.core.quic;

import kfc.udp.core.signaling.SignalingMsg;
import kfc.udp.core.signaling.WebSocketClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tech.kwik.core.QuicClientConnection;
import tech.kwik.core.QuicStream;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * QUIC 접속자 — 로컬 TCP 리스너를 열고, 마크가 붙으면 홀펀칭 후 QUIC으로 방장에게 잇는다.
 * <p>
 * 흐름: 리스너 오픈(마크에 포트 반환) → 마크 접속 → 후보 수집 → 페어 세션에서 방장 등장을 기다려
 * 지문·후보 교환 → 홀펀칭 → <b>수신 루프를 kwik에 넘기고</b> QUIC 연결 → 지문 대조 → 스트림 파이프.
 * <p>
 * <b>방장 등장을 기다리는 이유</b> — 시그널링 서버는 지금 붙어 있는 peer에게만 중계한다. 페어 세션에
 * 먼저 들어가 놓고 후보를 바로 쏘면 방장이 아직 없어서 그대로 버려진다. 그래서 control 메시지로
 * 방장 peer({@code h…})가 보일 때까지 기다린 뒤 보낸다.
 * <p>
 * <b>지문 대조 시점</b> — kwik의 내장 검증은 인증서 이름을 접속 주소와 맞춰 보는데, 홀펀칭으로 고른
 * 주소는 미리 알 수 없어 인증서에 넣을 수 없다(peer-reflexive면 방장도 모른다). 그래서 내장 검증을
 * 끄고 <b>핸드셰이크 직후·데이터 전송 전에</b> 지문을 직접 대조한다. TLS 1.3 핸드셰이크가 끝난
 * 시점에 상대는 이미 개인키 소유를 증명했으므로 동등하게 안전하다. 대가로 연결마다 kwik이 stdout에
 * INSECURE 경고를 한 줄 찍는다 — 후보 IP를 전부 SAN에 넣으면 없앨 수 있지만, peer-reflexive 주소가
 * SAN에 없어 연결이 아예 실패하는 경우가 생기므로 그 교환은 하지 않는다.
 */
public final class QuicClient {

    private static final Logger LOG = LoggerFactory.getLogger("quic-client");

    /**
     * 스트림 수신 버퍼 — kwik 기본값은 250KB 인데 방장 쪽 기본값은 1MB 라 비대칭이다.
     * 청크가 흐르는 방향(방장→접속자)의 상한이 이 값이므로 방장과 같게 맞춘다. 연결 레벨
     * 버퍼는 kwik 이 이 값의 10배로 잡는다(MAX_DATA_FACTOR).
     */
    private static final long STREAM_BUFFER = 1_000_000L;

    /** 첫 후보들의 핸드셰이크 한도 — 안 되면 빨리 포기하고 다음 후보로 넘어간다. */
    private static final long TRY_HANDSHAKE_MS = 1_500;
    /** 마지막 후보는 넉넉히 — 더 갈 곳이 없다. */
    private static final long LAST_HANDSHAKE_MS = 8_000;
    /** initialRtt 바닥값. 실제보다 낮게 주면 손실 판정이 과민해진다(위 handshake 주석). */
    private static final long RTT_FLOOR_MS = 50;

    /** 방장이 페어 세션에 나타나기를 기다리는 한도. */
    private static final long PEER_WAIT_MS = 15_000;
    /**
     * 1차(직결 전용) 한도. 시그널링·coturn 이 다 가까이 있는 배포 환경에서, 홀펀칭이 되는 조합이면
     * 이 안에 거의 항상 판명난다 — 안 되면 더 기다려도 대개 소용없다. 예전 WebRTC 구현이 쓰던
     * 값(2초)을 그대로 가져왔다.
     */
    private static final long DIRECT_ATTEMPT_MS = 2_000;
    /** QUIC PING 간격 — 방장 유휴 시간(30초)의 절반. */
    private static final long PING_MS = 15_000;
    /**
     * 마크 연결이 끝난 뒤 터널을 닫기까지 기다리는 시간 — 마지막 데이터(스트림 FIN)가 방장에게
     * 닿을 여유다. 방장 쪽이 방을 닫을 때 2초 기다리는 것과 같은 이유(KfcudpClient 주석).
     */
    private static final long CLOSE_AFTER_MS = 2_000;
    /** 2차(중계 허용) 한도 — 예전 구현과 같은 30초. */
    private static final long RELAY_ATTEMPT_MS = 15_000;

    /** 위 시간 중 방장 relay 주소로 직접 보내 보는 몫 — 되는 망이면 한 왕복에 끝난다. 나머지는 내 allocation 을 거쳐 시도한다. */
    private static final long RAW_RELAY_MS = 3_000;
    /** 페어 세션을 열어 둘 시간의 기준 — 두 단계가 다 끝날 때까지 트리클을 받아야 한다. */
    private static final long PUNCH_MS = DIRECT_ATTEMPT_MS + RELAY_ATTEMPT_MS;
    /**
     * 방 입장 대기(서버가 방의 동시 협상 자리가 찼다고 알린 429) 때 다시 붙기 전 기다리는 시간 — 협상은 보통 몇 초라 조금씩 늘린다.
     * 합이 20초인 이유: 마크는 이 터널에 붙은 뒤 30초 안에 답이 없으면 끊는데(로그인 대기), 기다린 뒤에 협상까지 끝내야 한다.
     * 횟수(처음 + 5번)는 서버의 IP 당 분당 접속 시도 한도(20회, rendezvous.go allowJoin) 안에 넉넉히 들어간다.
     */
    private static final long[] ROOM_BUSY_WAITS_MS = {2_000, 3_000, 4_000, 5_000, 6_000};

    private final boolean relayOnly;
    private String turnUrl;
    private String turnUser;
    private String turnPass;
    private final String signalingUrl;
    private final String stunUrl;
    private final String roomId;
    private final int localPort;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile ServerSocket listener;
    private volatile QuicClientConnection quic;
    private volatile QuicIce ice;
    /** 이 연결이 확정한 경로 — 직결/중계 표시는 이 후보로 판정한다. */
    private volatile QuicIce.Candidate path;
    /** 열려 있는 랑데부 연결 — 중계 폴백에서 후보를 추가로 흘려보낼 때 쓴다. */
    private volatile WebSocketClient pairSession;
    /** 서버 접속 기록용 버전 정보(QuicBridge.clientInfo) — 이미 URL 인코딩돼 있다. */
    public volatile String info = "";
    /** 방장이 협상 때 준 접속 표 — 모든 스트림 맨 앞에 싣는다(QuicHost.tickets 주석). */
    private volatile byte[] ticket;
    /** 정품 토큰(있으면) — 랑데부 접속에 실어 서버의 접속 기록에 검증된 UUID 가 남게 한다(없어도 접속은 된다). */
    public volatile String authToken;
    /** 방 입장 대기 알림(몇 번째 대기, 최대 횟수) — 대기가 끝나 다시 붙었으면 첫 값이 0. QuicBridge 가 접속 화면에 띄운다(이 클래스는 게임을 모른다). */
    public volatile java.util.function.BiConsumer<Integer, Integer> onRoomBusy;
    /** 서버가 authToken 을 거절했을 때(401) 부른다 — 모드는 여기서 토큰을 버려 다음 접속이 새로 받게 한다(QuicProbe 는 비워 둔다). */
    public volatile Runnable onAuthRejected;
    /** 첫 연결 직전에 연결 스레드에서 한 번 부른다 — 네트워크를 기다려 받아야 하는 값(토큰·중계 계정)을 채운다. 부른 쪽(화면 스레드)을 막지 않으려고. */
    public volatile Runnable prepare;

    public void useTurn(String url, String user, String pass) {
        turnUrl = url;
        turnUser = user;
        turnPass = pass;
    }

    /** 접속하려는(접속한) 방 코드 — 신고가 어느 방 일인지 알리는 데 쓴다. */
    public String roomId() { return roomId; }

    /** URL 을 넘겨받는 이유는 {@link QuicHost} 생성자 주석과 같다(게임 밖에서도 돌아야 한다). */
    public QuicClient(String roomId, int localPort, String signalingUrl, String stunUrl,
                      String turnUrl, String turnUser, String turnPass, boolean relayOnly) {
        this.relayOnly = relayOnly;
        this.turnUrl = turnUrl;
        this.turnUser = turnUser;
        this.turnPass = turnPass;
        this.signalingUrl = signalingUrl;
        this.stunUrl = stunUrl;
        this.roomId = roomId;
        this.localPort = localPort;
    }

    /**
     * 리스너를 열고 <b>협상을 곧바로 시작한다</b>. 둘 다 즉시 반환한다.
     * <p>
     * 협상을 첫 TCP accept 까지 미루면 마크가 접속을 기다리는 시간에 시그널링·홀펀칭·QUIC
     * 핸드셰이크가 <b>직렬로</b> 얹혀 체감 지연이 그만큼 길어진다. 예전 WebRTC 클라이언트도
     * {@code start()} 에서 {@code connectPairSignaling()} 을 먼저 불러 마크 접속과 겹쳐 놨었다.
     */
    public void start() throws IOException {
        if (!running.compareAndSet(false, true)) return;
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress("127.0.0.1", localPort));
        listener = ss;
        LOG.debug("[quic-client] local listener 127.0.0.1:{}", localPort);

        Thread t = new Thread(this::acceptLoop, "quic-client-accept");
        t.setDaemon(true);
        t.start();

        // 마크가 붙기 전에 미리 붙여 둔다. 실패해도 여기서 죽이지 않고 serve() 에서 한 번 더
        // 시도한다 — 방이 아직 안 열렸는데 먼저 들어온 경우 등.
        Thread warm = new Thread(() -> {
            try {
                ensureConnected();
            } catch (Exception e) {
                LOG.debug("[quic-client] 선행 협상 실패(접속 시 재시도): {}", e.getMessage());
            }
        }, "quic-client-warmup");
        warm.setDaemon(true);
        warm.start();
    }

    /**
     * 이 세션의 연결 방식 — {@code null} = 아직 안 붙음(= quic 세션이 아님).
     * <b>중계는 3단계에서 붙는다</b>: 지금은 홀펀칭만 있으므로 붙었으면 항상 직결이다.
     * 호출부가 {@code != null} 을 "우리 방의 접속자 세션인지" 판별에 쓰므로(KfcudpClient의
     * isGuestSession) 붙기 전에는 반드시 null 이어야 한다.
     */
    public Boolean usesRelay() {
        QuicClientConnection c = quic;
        QuicIce agent = ice;
        QuicIce.Candidate p = path;
        if (c == null || !c.isConnected() || agent == null || p == null) return null;
        return agent.usesRelay(p);
    }

    /** 방장 쪽과 같은 이유로 정리를 뒤로 넘긴다({@code QuicHost.close} 주석) — 부르는 쪽을 막지 않는다. */
    public void close() {
        if (!running.compareAndSet(true, false)) return;
        ServerSocket ss = listener;
        // 리스너는 바로 닫는다 — 이건 로컬 소켓이라 즉시 끝나고, 닫아야 새 접속이 안 들어온다.
        if (ss != null) try { ss.close(); } catch (IOException ignored) {}
        // 랑데부도 바로 닫는다 — 방장이 leave 를 받아 이 접속 협상을 끊는다(QuicHost.negotiations).
        WebSocketClient ps = pairSession;
        if (ps != null) ps.close();

        QuicClientConnection q = quic;
        QuicIce agent = ice;
        Thread t = new Thread(() -> {
            long t0 = System.currentTimeMillis();
            if (agent != null) agent.releaseTurn(); // kwik 이 소켓을 닫기 전에 — 닫은 뒤엔 해제 요청을 못 보내 서버에 300초 남는다
            if (q != null) q.close();
            if (agent != null) agent.close();
            LOG.debug("[quic-client] stopped ({}ms)", System.currentTimeMillis() - t0);
        }, "quic-client-close");
        t.setDaemon(true);
        t.start();
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket tcp = listener.accept();
                tcp.setTcpNoDelay(true);
                Thread conn = new Thread(() -> serve(tcp), "quic-client-conn");
                conn.setDaemon(true);
                conn.start();
            } catch (IOException e) {
                if (running.get()) LOG.debug("[quic-client] accept 종료: {}", e.getMessage());
                return;
            }
        }
    }

    /**
     * QUIC PING 을 주기적으로 보낸다 — 마크 트래픽이 뜸한 순간에도 연결과 NAT·중계 경로가 살아 있게.
     * libwebrtc 가 연결마다 체크를 보내 경로를 유지하던 것과 같은 역할이다.
     * <p>
     * kwik 의 {@code keepAlive()} 는 쓰지 않는다. 그게 만드는 스케줄러 스레드
     * ({@code KeepAliveActor.createScheduler}: 기본 팩토리)가 <b>데몬이 아니라서</b>, 연결이 남은 채
     * 게임을 끄면 JVM 이 종료되지 못하고 마크 종료 감시가 15초 뒤 크래시 리포트를 남겼다
     * ("Client shutdown from post-main"). 여기선 데몬 스레드로 직접 보낸다.
     */
    /** PING 한 번 — 경로를 옮긴 직후 밀린 재전송이 새 경로로 바로 나가게 kwik 을 깨운다. */
    private static void pingNow(QuicClientConnection conn) {
        try {
            conn.getClass().getMethod("ping").invoke(conn);
        } catch (Exception ignored) {
            // 끊겼거나 kwik 에 ping() 이 없다 — 다음 전송 때 어차피 새 경로로 나간다
        }
    }

    private void startPing(QuicClientConnection conn) {
        // ping() 은 구현 클래스에만 공개돼 있다. 그 클래스를 직접 참조하면 부모 타입이 든 agent15 가
        // 컴파일 경로에 있어야 하는데 kwik POM 은 runtime 스코프라, 의존성을 늘리지 않고 리플렉션으로 부른다.
        java.lang.reflect.Method ping;
        try {
            ping = conn.getClass().getMethod("ping");
        } catch (NoSuchMethodException e) {
            LOG.warn("[quic-client] kwik 에 ping() 이 없다 — PING 없이 진행한다");
            return;
        }
        Thread t = new Thread(() -> {
            while (running.get() && conn.isConnected()) {
                try {
                    Thread.sleep(PING_MS);
                    ping.invoke(conn);
                } catch (Exception e) {
                    return; // 끊겼거나 닫히는 중
                }
            }
        }, "quic-client-ping");
        t.setDaemon(true);
        t.start();
    }

    /** 마크 연결이 끝나면 터널도 닫는다 — 한 번만(펌프는 방향마다 부른다). */
    private final AtomicBoolean closing = new AtomicBoolean();

    /** 지금 터널을 타고 있는 마크 접속 수. */
    private final java.util.concurrent.atomic.AtomicInteger active = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * 마지막 마크 접속이 끝나면 터널(QUIC 연결·중계 할당·PING)을 닫는다. 예전엔 닫지 않아서 다음 접속이나
     * 게임 종료 때까지 방장과의 연결과 coturn allocation 을 붙잡고 있었다(40분 남은 사례가 있었다).
     */
    private void closeSoon() {
        if (!closing.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try { Thread.sleep(CLOSE_AFTER_MS); } catch (InterruptedException ignored) {}
            // 그 사이 새 접속이 왔으면 닫지 않는다 — ViaFabricPlus 자동 감지는 버전을 묻는 접속을 먼저 열고 닫은 뒤 게임 접속을 연다.
            if (active.get() > 0) { closing.set(false); return; }
            LOG.debug("[quic-client] 마크 연결이 끝나 터널을 닫는다");
            close();
        }, "quic-client-close-soon");
        t.setDaemon(true);
        t.start();
    }

    /** 연결은 한 번만 세우고 이후 TCP 접속은 스트림만 새로 연다 — QUIC이 다중화를 해 준다. */
    private void serve(Socket tcp) {
        active.incrementAndGet();
        AtomicBoolean ended = new AtomicBoolean(); // 끝남 알림은 방향마다 와서 접속당 한 번만 센다
        try {
            QuicClientConnection conn = ensureConnected();
            QuicStream stream = conn.createStream(true);
            stream.getOutputStream().write(ticket); // 표 없는 스트림은 방장이 연결째 끊는다
            QuicPump.wire(tcp, stream.getInputStream(), stream.getOutputStream(), "client", () -> {
                if (ended.compareAndSet(false, true) && active.decrementAndGet() == 0) closeSoon();
            });
        } catch (Exception e) {
            if (ended.compareAndSet(false, true)) active.decrementAndGet();
            LOG.warn("[quic-client] 연결 실패: {}", e.getMessage() != null ? e.getMessage() : e.toString());
            refuseLogin(tcp, e.getMessage() != null ? e.getMessage() : kfc.udp.core.Core.env().t("err.handshake"));
        }
    }

    /**
     * 마크에게 사유를 알리고 닫는다 — 그냥 끊으면 마크는 "Internal Exception: IOException 현재 연결은 … 종료되었습니다" 만 보여 주고
     * 진짜 이유(방이 닫힘·거절·방장 응답 없음 등)는 로그에만 남았다. 로그인 단계의 Disconnect 패킷(0x00 + JSON 문구)은 마크가
     * 어느 버전에서든 그 문구를 접속 실패 화면에 그대로 띄운다. 쓰기만 닫고 잠깐 읽어 비워서 RST 로 패킷이 날아가지 않게 한다.
     */
    private static void refuseLogin(java.net.Socket tcp, String reason) {
        try {
            // 마크가 핸드셰이크를 보내고 로그인 단계로 넘어갈 때까지 기다린다 — 그 전에 보내면 아직 핸드셰이크 디코더라 "protocol change" 중에 연결을 닫아 버린다.
            tcp.setSoTimeout(3000);
            byte[] sink = new byte[512];
            if (tcp.getInputStream().read(sink) < 0) return;
            Thread.sleep(250);
            byte[] json = ("{\"text\":" + quote(reason) + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
            body.write(0x00); // 로그인 Disconnect
            writeVarInt(body, json.length);
            body.write(json);
            java.io.OutputStream out = tcp.getOutputStream();
            writeVarInt(out, body.size());
            body.writeTo(out);
            out.flush();
            tcp.shutdownOutput();
            tcp.setSoTimeout(1500);
            while (tcp.getInputStream().read(sink) >= 0) { /* 마크가 끊을 때까지(최대 1.5초) */ }
        } catch (IOException | InterruptedException ignored) {
        } finally {
            try { tcp.close(); } catch (IOException ignored) {}
        }
    }

    private static void writeVarInt(java.io.OutputStream o, int v) throws IOException {
        while ((v & ~0x7F) != 0) { o.write((v & 0x7F) | 0x80); v >>>= 7; }
        o.write(v);
    }

    private static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    // 선행 협상(warmup)이 시간 제한을 꽉 채워 실패했으면, 마크의 접속 요청이 곧바로 같은 협상을 한 번 더 15초씩 해 봤자 결과가 같다(마크의 로그인 대기도 30초다) —
    // 같은 실패를 바로 돌려줘서 접속자는 두 배 기다리지 않고, 중계 할당도 두 번 잡지 않는다. 방이 없다·거절됐다처럼 빨리 끝난 실패는 다시 해 볼 수 있으므로 캐시하지 않는다.
    private volatile Exception lastTimeoutFailure;
    private volatile long lastTimeoutFailureAt;
    private static final long TIMEOUT_FAILURE_REUSE_MS = 20_000;

    /** 연결을 한 번만 세운다 — start() 의 선행 협상과 첫 accept 가 겹쳐도 한 번만 붙는다. */
    private synchronized QuicClientConnection ensureConnected() throws Exception {
        QuicClientConnection conn = quic;
        if (conn != null && conn.isConnected()) return conn;
        Runnable p = prepare;
        if (p != null) {
            prepare = null;
            p.run();
        }
        Exception prev = lastTimeoutFailure;
        if (prev != null && System.currentTimeMillis() - lastTimeoutFailureAt < TIMEOUT_FAILURE_REUSE_MS) throw prev;
        lastTimeoutFailure = null;
        // 닫힌 뒤엔 새로 붙지 않는다. 선행 협상이 실패하면 기다리던 serve() 가 여기로 들어오는데, 그 사이
        // close() 됐으면(재접속으로 새 클라이언트가 생김) 유령 협상이 방장 자리와 coturn 할당을 붙잡았다.
        if (!running.get()) throw new IOException("이미 닫힌 연결");
        long t0 = System.currentTimeMillis();
        try {
            conn = connectToHost();
        } catch (Exception e) {
            if (System.currentTimeMillis() - t0 >= 10_000) { // 시간 제한을 꽉 채운 실패만 재사용한다
                lastTimeoutFailure = e;
                lastTimeoutFailureAt = System.currentTimeMillis();
            }
            throw e;
        }
        quic = conn;
        return conn;
    }

    // ── ICE → QUIC ───────────────────────────────────────────────────────────

    /**
     * 접속 시도 하나. <b>시도가 어떻게 끝나든 그 시도의 agent(중계 자리 포함)는 여기서 닫는다.</b>
     * <p>
     * 예전엔 두 군데가 새고 있었다 — 시도가 예외(방 없음·응답 없음·차단 등)로 끝나면 agent 를 안 닫았고, 다음 시도가
     * {@code ice = agent} 로 덮어쓰면 앞 것은 아무도 닫을 수 없었다. 「중계 통신 강제」로 접속하다 실패하면 이미 잡은
     * 중계 자리가 남아, 갱신 스레드가 게임이 꺼질 때까지 서버에 붙들고 있었다(가짜 중계 서버로 재현: 실패 5번 → 자리 5개).
     * 계정당 8개 한도라 그렇게 쌓이면 이후 방을 열 때 486(할당 한도)이 났다.
     */
    private QuicClientConnection connectToHost() throws Exception {
        QuicIce prev = ice;
        if (prev != null) prev.close(); // 앞 시도(연결이 끊겼거나 실패한)의 자리를 남기지 않는다
        dropPairSession(); // 앞 시도의 랑데부 연결도 — 남겨 두면 방장이 이 접속자를 향한 협상을 계속 붙들고 있다
        QuicIce agent = new QuicIce(stunUrl, relayOnly);
        ice = agent;
        try {
            return connectWith(agent);
        } catch (Exception e) {
            agent.close();
            dropPairSession(); // 실패한 시도의 랑데부 연결을 바로 닫는다 → 서버가 방장에게 leave 를 보내 협상 자리(동시 4명)를 돌려준다
            throw e;
        }
    }

    /**
     * 랑데부에 붙는다. 방의 동시 협상 자리가 차 있으면(서버 X-Busy → 메시지의 {@code busy=}) 접속 화면에 "입장 대기"를 띄우고
     * {@link #ROOM_BUSY_WAITS_MS} 만큼 기다렸다 다시 붙는다. 다른 429(IP·계정 한도)는 기다려도 안 풀리거나 서버 벌점만 쌓이므로 여기서 다시 하지
     * 않는다(WebSocketClient.connect 가 두 번까지 조용히 다시 한다). 기다리는 사이 닫혔으면(취소·다른 방 접속) 더 붙지 않는다.
     */
    private void connectWaitingForRoom(WebSocketClient pair) throws Exception {
        for (int wait = 0; ; wait++) {
            try {
                pair.connect();
                if (wait > 0) notifyRoomBusy(0);
                return;
            } catch (IOException e) {
                if (!String.valueOf(e.getMessage()).contains(" busy=")) throw e;
                if (wait >= ROOM_BUSY_WAITS_MS.length) throw new IOException(kfc.udp.core.Core.env().t("err.room_busy"));
                if (!running.get()) throw new IOException("이미 닫힌 연결");
                notifyRoomBusy(wait + 1);
                LOG.info("[quic-client] 방의 동시 접속 자리가 차서 기다린다 ({}/{})", wait + 1, ROOM_BUSY_WAITS_MS.length);
                Thread.sleep(ROOM_BUSY_WAITS_MS[wait] + (long) (Math.random() * 500)); // 같이 막힌 사람들이 한꺼번에 다시 몰리지 않게 조금씩 엇갈리게
                if (!running.get()) throw new IOException("이미 닫힌 연결");
            }
        }
    }

    private void notifyRoomBusy(int wait) {
        java.util.function.BiConsumer<Integer, Integer> cb = onRoomBusy;
        if (cb != null) cb.accept(wait, ROOM_BUSY_WAITS_MS.length);
    }

    /** 지금 열려 있는 랑데부 연결을 닫는다. 실패한 시도가 68초 동안 방장의 협상 자리를 붙잡고 있어, 재시도하면 자리가 차서 방장이 받아 주지 않던 원인이다. */
    private void dropPairSession() {
        WebSocketClient ps = pairSession;
        pairSession = null;
        if (ps != null) ps.close();
    }

    private QuicClientConnection connectWith(QuicIce agent) throws Exception {
        // 단계별 소요를 남긴다 — "접속이 느리다" 를 추측이 아니라 숫자로 좁히려면 이게 필요하다.
        long t0 = System.currentTimeMillis();
        // 중계 강제면 접속자도 allocation 을 잡는다 — 방장에게 내 IP 대신 coturn 주소만 알려준다.
        if (relayOnly) agent.enableTurn(turnUrl, turnUser, turnPass);
        List<QuicIce.Candidate> gathered = agent.gather();

        long tGather = System.currentTimeMillis();
        String expectedFp = exchange(agent);
        // IP 는 직결할 때만 주고받는다: 방장의 후보를 보기 전에는 내 후보를 보내지 않는다. 방장은 host → srflx → relay 순으로 보내므로
        // 첫 후보가 relay 면 방장이 중계 전용이다 — 그러면 나도 중계로만 간다(중계 2번).
        boolean viaRelay = relayOnly || agent.awaitFirstRemoteIsRelay(PEER_WAIT_MS);
        if (viaRelay && !relayOnly) {
            agent.enableTurn(turnUrl, turnUser, turnPass);
            gathered = agent.gather();
        }
        if (viaRelay) agent.forceRelay();
        List<QuicIce.Candidate> mine = QuicIce.advertised(gathered, viaRelay);
        if (mine.isEmpty()) {
            throw new IOException(failure("err.need_relay", 'T', viaRelay, agent));
        }
        WebSocketClient pairNow = pairSession;
        if (pairNow != null) {
            for (QuicIce.Candidate c : mine) pairNow.send(SignalingMsg.candidate(c.line(), "0"));
        }
        long tExchange = System.currentTimeMillis();

        // ── 2단계 시도. 예전 WebRTC 구현의 순서를 그대로 옮겼다.
        //
        // 1차는 <b>직결 후보만</b> 쓴다(2초). 중계를 섞으면 TURN 이 홀펀칭보다 먼저 성사돼서,
        // 직결이 되는 상대인데도 중계로 확정돼 버린다 — 실제로 그렇게 붙은 보고가 있었다.
        // 2차는 우리 allocation 까지 잡고 중계를 허용한다. 「중계 통신 강제」를 켜지 않아도
        // 그렇게 한다. 그게 "자동" 의 뜻이다: 직결이 되면 직결, 안 되면 중계.
        //
        // 어느 한쪽이라도 중계 강제면 1차는 건너뛴다 — 직결 쌍이 아예 만들어지지 않으므로
        // 2초를 그냥 버리는 셈이다("중계를 켜면 접속이 더 늘어진다"의 원인).
        //
        // ownLoop=true — connect 전이라 kwik이 아직 소켓을 읽지 않는다.
        QuicIce.Candidate picked = null;
        if (!viaRelay) {
            picked = agent.punchDirectOnly(DIRECT_ATTEMPT_MS, true);
            if (picked == null) LOG.info("[quic-client] 1차 직결 {}ms 안에 안 됨 (상대 후보 {}) — 중계 포함으로 넘어간다", DIRECT_ATTEMPT_MS, agent.remoteSummary());
        }

        if (picked == null) {
            // VPN·대칭 NAT 뒤 접속자는 광고한 후보와 실제 출처가 달라 방장이 권한을 못 걸고, 그래서
            // 방장의 relay 후보로도 못 간다 — 우리가 allocation 을 잡으면 나가는 방향만 쓰므로 그
            // 문제가 사라진다(보고: "중계 강제를 끄고 들어가니 서버 연결 실패").
            if (!viaRelay && turnUrl != null) {
                // 1차에서 돌던 수신 루프를 먼저 멈춘다. allocate 는 응답을 직접 읽는데, 루프가 살아
                // 있으면 그 응답을 가로채 버려서 "allocate 무응답"이 났다 — 즉 자동 모드에서 직결이
                // 안 될 때 중계로 넘어가는 길이 통째로 막혀 있었다. punch 가 루프를 다시 켠다.
                agent.stopOwnLoop();
                agent.enableTurn(turnUrl, turnUser, turnPass);
                WebSocketClient ps = pairSession;
                if (ps != null) {
                    for (QuicIce.Candidate c : QuicIce.advertised(agent.gather(), true)) {
                        ps.send(SignalingMsg.candidate(c.line(), "0"));
                    }
                }
            }
            // 먼저 방장의 relay 주소로 그냥 보내 본다(중계 1번). 답이 없으면 내 망에서 그 길이 막힌 것이니(VPN·방화벽·대칭 NAT)
            // 내 allocation 을 거쳐 방장 relay 로 보낸다 — 자리를 잡기만 하고 안 거치면 17초 뒤에 실패할 뿐이었다.
            boolean canDetour = !viaRelay && agent.hasTurn();
            picked = agent.punch(canDetour ? RAW_RELAY_MS : RELAY_ATTEMPT_MS, true);
            if (picked == null && canDetour) {
                LOG.info("[quic-client] 방장 중계 주소로 직접 보내서는 {}ms 안에 답이 없다 — 내 중계 자리를 거쳐 다시 시도", RAW_RELAY_MS);
                picked = agent.punchViaOwnRelay(RELAY_ATTEMPT_MS - RAW_RELAY_MS, true);
            }
            if (picked == null) LOG.info("[quic-client] 2차(중계 허용) {}ms 안에도 안 됨 (상대 후보 {}, 중계 계정 {})", RELAY_ATTEMPT_MS, agent.remoteSummary(), turnUrl != null ? "있음" : "없음");
        }

        if (picked == null) {
            String why = failure(viaRelay ? "err.no_relay_path" : "err.no_path", 'P', viaRelay, agent);
            agent.close();
            throw new IOException(why);
        }
        // 여기서 반드시 손을 떼야 한다. 우리 루프와 kwik 루프가 같이 돌면 패킷을 서로 훔쳐간다.
        agent.stopOwnLoop();
        long tPunch = System.currentTimeMillis();

        // 응답한 후보를 차례로 시도한다. 첫 후보에 커밋하면 안 된다 — STUN 체크는 통했는데 QUIC 이
        // 그 경로로 못 붙는 경우가 실제로 있다(실측: srflx 가 213ms 에 응답했지만 핸드셰이크가
        // 10초 타임아웃까지 끌었고 relay 로 바꾸니 즉시 붙었다). 그때 10초를 버리는 게 체감 지연의
        // 가장 큰 덩어리였다.
        List<QuicIce.Candidate> tries = new java.util.ArrayList<>();
        tries.add(picked);
        for (QuicIce.Candidate c : agent.responsiveCandidates()) {
            if (!tries.contains(c)) tries.add(c);
        }

        IOException last = null;
        for (int i = 0; i < tries.size(); i++) {
            QuicIce.Candidate cand = tries.get(i);
            boolean lastTry = i == tries.size() - 1;
            try {
                QuicClientConnection conn = handshake(agent, cand, expectedFp, lastTry);
                this.path = cand;
                // 게임 중 경로가 바뀌어도 이어지게 — 끊기면 다른 후보로 옮기고 PING 으로 kwik 을 깨운다(QuicIce 주석).
                agent.startPathMonitor(cand.address(), () -> pingNow(conn));
                long tDone = System.currentTimeMillis();
                // 경로는 상대 후보 종류가 아니라 <b>실제로 중계를 타는지</b>다 — 내가 중계 강제면 상대의
                // srflx 로 보내도 내 allocation 을 거친다.
                LOG.info("[quic-client] connected (지문 확인됨) 경로={} — 후보수집 {}ms,"
                                + " 시그널링 {}ms, 홀펀칭 {}ms, QUIC 핸드셰이크 {}ms, 합계 {}ms",
                        agent.usesRelay(cand) ? "relay" : cand.type(), tGather - t0, tExchange - tGather, tPunch - tExchange,
                        tDone - tPunch, tDone - t0);
                // 붙었으면 랑데부는 더 쓸 일이 없다 — 바로 닫아 서버의 방당 동시 접속 자리를 돌려준다.
                WebSocketClient ps = pairSession;
                if (ps != null) {
                    // 서버에 "접속했다"고 직접 알린다 — 방장이 접속 확인을 안 해 줘도(방장 모드를 고친 경우) 같은 방에 있었다는 기록이 남아, 그 방장을 신고할 수 있다.
                    ps.send("{\"up\":true}");
                    ps.close();
                }
                return conn;
            } catch (IOException e) {
                last = e;
                LOG.debug("[quic-client] typ={} 경로로는 QUIC 이 안 붙는다 ({}) — 다음 후보로",
                        cand.type(), e.getMessage());
            }
        }
        String why = failure("err.handshake", 'Q', viaRelay, agent);
        agent.close();
        throw new IOException(why, last);
    }

    /** 접속 실패 문구 — 제보만으로 어디서 막혔는지 좁힐 수 있게 진단 코드를 붙인다. */
    private static String failure(String key, char stage, boolean viaRelay, QuicIce agent) {
        return kfc.udp.core.Core.env().t(key) + " [" + failCode(stage, viaRelay, agent.remoteSummary(), agent.hasTurn()) + "]";
    }

    /**
     * 예: {@code P-A-h1s1r1-t1} — 단계(T 중계를 못 씀, P 경로를 못 뚫음, Q 핸드셰이크 실패) · A 자동/R 중계 ·
     * 받은 방장 후보 수(host/srflx/relay) · 내 중계 자리(t1/t0). 주소는 넣지 않는다.
     */
    static String failCode(char stage, boolean viaRelay, String remoteSummary, boolean hasTurn) {
        return stage + "-" + (viaRelay ? 'R' : 'A') + "-"
                + remoteSummary.replace("host ", "h").replace("srflx ", "s").replace("relay ", "r").replace(" / ", "")
                + "-t" + (hasTurn ? 1 : 0);
    }

    /**
     * 후보 하나로 QUIC 핸드셰이크 + 지문 대조.
     *
     * @param lastTry 마지막 후보면 넉넉히 기다린다. 그 앞 후보들은 <b>짧게 끊고 다음으로 넘긴다</b> —
     *                안 되는 경로에서 10초를 버리는 것이 체감 지연의 주범이었다.
     */
    private QuicClientConnection handshake(QuicIce agent, QuicIce.Candidate cand,
                                           String expectedFp, boolean lastTry) throws Exception {
        InetSocketAddress to = cand.address();
        // noServerCertificateCheck 를 쓰면 kwik 이 연결마다 "SECURITY WARNING: INSECURE" 를 stdout 에
        // 찍는다. 여기선 잘못된 경보다 — 인증서 검증은 끄는 게 아니라 아래 지문 대조로 대신한다
        // (데이터를 보내기 전에 끊는다). kwik 이 이 경고만 끄라고 열어 둔 속성이다.
        System.setProperty("tech.kwik.core.no-security-warnings", "true");
        QuicClientConnection conn = QuicClientConnection.newBuilder()
                .host(to.getAddress().getHostAddress()).port(to.getPort())
                .applicationProtocol(QuicHost.ALPN)
                .socketFactory(dest -> agent.socket())   // 뚫어 놓은 그 소켓 그대로
                .noServerCertificateCheck()              // 대신 아래에서 지문을 직접 대조(클래스 주석)
                .connectTimeout(Duration.ofMillis(lastTry ? LAST_HANDSHAKE_MS : TRY_HANDSHAKE_MS))
                // 방장 기본값(1MB)과 같게 — 기본 250KB 면 청크 방향이 먼저 막힌다(상단 주석).
                .defaultStreamReceiveBufferSize(STREAM_BUFFER)
                // kwik 의 기본 initialRtt 는 500ms 다(RttEstimator) — 첫 손실 판정이 그만큼 늦다.
                // 홀펀칭에서 잰 왕복을 넘기되 <b>바닥을 둔다</b> — 실제보다 낮게 주면 손실 판정이
                // 과민해져 불필요한 재전송이 늘어난다(KcpCore 의 RTO_MIN 과 같은 이유).
                .initialRtt((int) Math.max(RTT_FLOOR_MS, agent.lastRttMs()))
                // 연결 ID 길이를 고정한다 — 경로가 바뀐 패킷을 연결 ID 로 알아보는데(QuicIce.IceSocket),
                // short header 에는 길이가 안 실려서 양쪽이 약속한 값이어야 한다(방장 kwik 기본값 8).
                .connectionIdLength(QuicIce.IceSocket.CID_LENGTH)
                .logger(KwikLog.quiet())                 // 필수(기본값 없음)
                .build();
        conn.connect();

        // ── 지문 대조: 여기까지 데이터는 한 바이트도 안 보냈다.
        List<X509Certificate> chain = conn.getServerCertificateChain();
        String actual = chain.isEmpty() ? "" : QuicCert.fingerprint(chain.get(0));
        if (!expectedFp.equals(actual)) {
            conn.close();
            throw new IOException(kfc.udp.core.Core.env().t("err.fingerprint"));
        }
        startPing(conn);
        return conn;
    }

    /**
     * 랑데부 서버를 통해 방장의 지문과 후보를 받는다(내 후보는 부른 쪽이 방장 것을 본 뒤에 보낸다)(서버 rendezvous.go).
     * 서버가 이 연결을 방장에게만 이어 주므로, 여기로 오는 지문·후보는 방장이 보낸 것뿐이다 —
     * 예전 페어 세션처럼 제3자가 가짜 지문을 먼저 넣을 수 없다.
     * 연결은 {@code punch()} 가 끝날 때까지 열어 둔다 — 트리클로 늦게 오는 후보도 받아야 한다.
     *
     * @return 방장 인증서 지문
     */
    private String exchange(QuicIce agent) throws Exception {
        CompletableFuture<String> hostFp = new CompletableFuture<>();

        java.util.concurrent.atomic.AtomicInteger hostCandidates = new java.util.concurrent.atomic.AtomicInteger();
        // relay=1 이면 방장이 곧장 중계로 간다(QuicHost.onJoin 주석).
        WebSocketClient pair = new WebSocketClient(
                signalingUrl + "/rv/" + roomId + "/join?relay=" + (relayOnly ? 1 : 0)
                        + (authToken != null ? "&token=" + java.net.URLEncoder.encode(authToken, java.nio.charset.StandardCharsets.UTF_8) : "")
                        + (info.isEmpty() ? "" : "&" + info)) {
            @Override public void onConnected() {} // 후보는 방장 것을 본 뒤에 보낸다(connectWith)

            @Override public void onMessage(String type, String json) {
                String error = SignalingMsg.field(json, "error");
                if (error != null) {
                    // no-host: 방이 없다(닫혔거나 코드가 틀림) — 예전엔 15초를 다 기다린 뒤에야 알았다.
                    hostFp.completeExceptionally(new IOException(kfc.udp.core.Core.env().t("no-host".equals(error)
                            ? "err.no_host"
                            : "err.host_closed")));
                    return;
                }
                if (SignalingMsg.has(json, "description")) {
                    String desc = SignalingMsg.object(json, "description");
                    String t = desc != null ? SignalingMsg.field(desc, "type") : null;
                    if (QuicHost.MSG_ANSWER.equals(t)) {
                        hostFp.complete(SignalingMsg.field(desc, "spd"));
                    } else if (QuicHost.MSG_BUSY.equals(t)) {
                        hostFp.completeExceptionally(new IOException(kfc.udp.core.Core.env().t("err.host_busy")));
                    } else if (QuicHost.MSG_NO_RELAY.equals(t)) {
                        hostFp.completeExceptionally(new IOException(
                                "방장이 중계 통신 강제인데 중계 서버를 쓸 수 없는 상태입니다 (방장이 정품 인증을 받았는지 확인하세요)"));
                    }
                    return;
                }
                if (SignalingMsg.has(json, "candidate")) {
                    String cand = SignalingMsg.object(json, "candidate");
                    if (cand == null) return;
                    QuicIce.Candidate c = QuicIce.Candidate.parse(SignalingMsg.field(cand, "spd"));
                    // 방장 한 명분 상한 — 방장이 이상하게 굴어도 여기서 멈춘다(Candidate.parse 주석).
                    if (c != null && hostCandidates.incrementAndGet() <= QuicIce.Candidate.MAX_PER_PEER) {
                        agent.addRemote(c);
                    }
                }
            }
        };
        try {
            pairSession = pair;
            try {
                connectWaitingForRoom(pair);
            } catch (IOException e) {
                // 서버가 이 계정·IP 를 밴했다(403) — "handshake failed: HTTP/1.1 403" 대신 이유를 알려 준다.
                String why = kfc.udp.core.Reject.message(e.getMessage()); // 서버가 사유 코드를 붙였으면 그 사유(제재 기간 포함)
                if (why != null) throw new IOException(why);
                if (String.valueOf(e.getMessage()).contains(" 429")) throw new IOException(kfc.udp.core.Core.env().t("err.busy")); // 자동 재시도(WebSocketClient.connect)까지 했는데도 제한에 걸렸다
                if (String.valueOf(e.getMessage()).contains(" 426")) throw new IOException(kfc.udp.core.Core.env().t("err.mod_outdated"));
                if (String.valueOf(e.getMessage()).contains(" 403")) throw new IOException(kfc.udp.core.Core.env().t("err.refused"));
                // 토큰이 없거나 틀렸다(401) — 정품 계정으로 로그인해야 접속할 수 있다.
                if (String.valueOf(e.getMessage()).contains(" 401")) {
                    Runnable cb = onAuthRejected;
                    if (cb != null && authToken != null) cb.run(); // 토큰을 실었는데 거절됐다 = 서버 비밀값이 바뀐 오래된 토큰 — 다음 시도는 새로 받는다
                    throw new IOException(kfc.udp.core.Core.env().t("err.not_premium"));
                }
                throw e;
            }
            String fp;
            try {
                fp = hostFp.get(PEER_WAIT_MS, TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                throw (IOException) e.getCause();
            } catch (java.util.concurrent.TimeoutException e) {
                // 방장은 있는데 답이 없다 — 방장 쪽 협상 자리가 꽉 찼거나(동시 4명) 방장이 멈췄다.
                // TimeoutException 은 메시지가 null 이라 그대로 올리면 "연결 실패: null" 만 남는다.
                throw new IOException(kfc.udp.core.Core.env().t("err.host_silent"));
            }
            if (fp == null || fp.isEmpty()) throw new IOException(kfc.udp.core.Core.env().t("err.no_fingerprint"));
            // "<지문> <접속 표>" — 표는 방장이 이 접속자에게만 준 일회용 값이다.
            String[] parts = fp.split(" ");
            try {
                if (parts.length != 2 || parts[0].isEmpty() || parts[1].length() != QuicHost.TICKET_BYTES * 2) throw new IllegalArgumentException();
                ticket = java.util.HexFormat.of().parseHex(parts[1]);
            } catch (IllegalArgumentException e) {
                throw new IOException(kfc.udp.core.Core.env().t("err.no_ticket"));
            }
            return parts[0];
        } finally {
            // 랑데부 연결은 punch 가 끝난 뒤에 닫는다 — 늦게 오는 후보를 놓치지 않게.
            Thread t = new Thread(() -> {
                // 중계 폴백까지 도는 동안 열려 있어야 한다 — 닫히면 폴백 후보를 못 보낸다.
                try { Thread.sleep(PUNCH_MS * 2 + 2_000); } catch (InterruptedException ignored) {}
                if (pairSession == pair) pairSession = null; // 그 사이 시작된 새 시도의 연결 참조를 지우면 안 된다
                pair.close();
            }, "quic-client-pair-close");
            t.setDaemon(true);
            t.start();
        }
    }
}
