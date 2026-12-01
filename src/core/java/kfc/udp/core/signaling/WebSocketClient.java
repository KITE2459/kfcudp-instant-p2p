package kfc.udp.core.signaling;

import kfc.udp.core.Reject;
import kfc.udp.core.room.PublicRoomAnnouncer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 시그널링 서버 WebSocket 클라이언트 — 자체 RFC 6455 구현.
 * <p>
 * 기존 java.net.http.WebSocket은 일부 서버/방화벽 조합에서 업그레이드 응답이
 * 오지 않아 핸드셰이크가 타임아웃되는 문제가 있었다. 최소한의 핸드셰이크
 * 헤더만 전송하도록 raw 소켓 기반으로 재구현. 외부 의존성 없음.
 */
public abstract class WebSocketClient {

    private static final Logger LOG = LoggerFactory.getLogger("signaling-ws");

    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final int CONNECT_TIMEOUT_MS   = 10_000; // TCP 연결 + 핸드셰이크 응답 한도
    private static final int MAX_FRAME_BYTES      = 16 * 1024 * 1024;
    /** 한 메시지(조각을 이은 것) 최대 크기 — 서버가 보내는 가장 큰 것(방 목록 스냅샷)보다 넉넉하다. */
    private static final int MAX_MESSAGE_BYTES = 1 << 20;
    /** 서버는 연결마다 9초 간격으로 ping을 보낸다 — 이보다 훨씬 오래(3회분 이상) 아무
     * 프레임도 안 오면 TCP만 살아 있고 실제로는 끊긴(NAT 매핑 만료·회선 전환 등) 연결이다. */
    protected static final int LIVENESS_TIMEOUT_MS = 30_000;

    private final String url;

    private volatile Socket socket;
    private volatile OutputStream out;
    private volatile boolean closedByUser = false;
    private volatile boolean disconnectNotified = false;

    private final Object writeLock = new Object();
    private static final SecureRandom RANDOM = new SecureRandom();

    public WebSocketClient(String url) {
        this.url = url;
    }

    /**
     * 동기 접속: TCP 연결 → RFC 6455 핸드셰이크 → 수신 스레드 시작 → onConnected().
     * 실패 시 예외를 던진다 (호출자가 재시도 판단).
     */
    public void connect() throws Exception {
        for (int attempt = 0; ; attempt++) {
            try {
                connectOnce();
                return;
            } catch (IOException e) {
                // 서버의 접속 속도 제한(429) — 잠깐 기다리면 풀린다. 사용자에게 바로 오류를 보이지 않고 두 번까지 조용히 다시 붙는다.
                long wait = retryAfterMs(e.getMessage());
                if (wait < 0 || attempt >= 2 || closedByUser) throw e;
                LOG.debug("[ws] 429 — {}ms 뒤 다시 시도({}/2)", wait, attempt + 1);
                Thread.sleep(wait);
            }
        }
    }

    /** 핸드셰이크 실패 메시지가 429 면 기다릴 시간(ms, 상한 4초), 아니면 -1.
     * 방 입장 대기(busy=, 서버 X-Busy)는 여기서 다시 하지 않는다 — 부르는 쪽(QuicClient)이 "입장 대기"를 보여 주며 더 길게 기다린다. */
    static long retryAfterMs(String message) {
        if (message == null || !message.contains("handshake failed: HTTP/1.1 429") || message.contains(" busy=")) return -1;
        long sec = 2;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("retry=(\\d{1,4})").matcher(message);
        if (m.find()) sec = Long.parseLong(m.group(1));
        return Math.min(Math.max(sec, 1), 4) * 1000L + (long) (Math.random() * 400);
    }

    private void connectOnce() throws Exception {
        URI uri = URI.create(url);
        boolean tls = "wss".equalsIgnoreCase(uri.getScheme());
        String host = uri.getHost();
        int port = uri.getPort() != -1 ? uri.getPort() : (tls ? 443 : 80);
        String path = (uri.getRawPath() == null || uri.getRawPath().isEmpty()) ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) path = path + "?" + uri.getRawQuery();

        // JVM 프록시 설정(런처가 주입하는 socksProxyHost 등)을 우회하고
        // 항상 "직접" 연결한다. 프록시가 설정된 환경에서
        // new Socket()은 프록시를 경유해 Connection refused/timeout이 날 수 있다.
        String socksHost = System.getProperty("socksProxyHost");
        String httpProxyHost = System.getProperty("http.proxyHost");
        if (socksHost != null || httpProxyHost != null) {
            LOG.warn("[ws] JVM proxy settings detected (socksProxyHost={}, http.proxyHost={}) — bypassing, connecting directly",
                    socksHost, httpProxyHost);
        }
        Socket s = new Socket(java.net.Proxy.NO_PROXY);
        InetSocketAddress addr = new InetSocketAddress(host, port); // DNS 조회는 RTT 측정에서 뺀다
        long connectStart = System.nanoTime();
        s.connect(addr, CONNECT_TIMEOUT_MS);
        SignalingRtt.record((System.nanoTime() - connectStart) / 1_000_000); // TCP 연결 = 왕복 1회
        path = requestPath(path);
        s.setTcpNoDelay(true);
        s.setSoTimeout(CONNECT_TIMEOUT_MS); // TLS·업그레이드 핸드셰이크 응답 한도

        boolean ok = false;
        try {
            if (tls) {
                javax.net.ssl.SSLSocket ssl = (javax.net.ssl.SSLSocket) ((javax.net.ssl.SSLSocketFactory)
                        javax.net.ssl.SSLSocketFactory.getDefault()).createSocket(s, host, port, true);
                // 기본 SSLSocket은 인증서 도메인을 확인하지 않는다 — 안 켜면 아무 도메인 인증서로 중간자 가능.
                javax.net.ssl.SSLParameters params = ssl.getSSLParameters();
                params.setEndpointIdentificationAlgorithm("HTTPS");
                ssl.setSSLParameters(params);
                ssl.startHandshake();
                s = ssl;
            }
            OutputStream o = new BufferedOutputStream(s.getOutputStream());
            InputStream  in = new BufferedInputStream(s.getInputStream());

            // 최소 헤더만 전송 (User-Agent 등 미포함)
            byte[] keyBytes = new byte[16];
            RANDOM.nextBytes(keyBytes);
            String key = Base64.getEncoder().encodeToString(keyBytes);

            String req = "GET " + path + " HTTP/1.1\r\n" +
                    "Host: " + host + ":" + port + "\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: " + key + "\r\n" +
                    "Sec-WebSocket-Version: 13\r\n" +
                    "\r\n";
            o.write(req.getBytes(StandardCharsets.ISO_8859_1));
            o.flush();

            String statusLine = readHeaderLine(in);
            if (statusLine == null || !statusLine.startsWith("HTTP/1.1 101")) {
                // 서버가 거절 사유를 헤더로 알려 준다(X-Reject, X-Reject-Until) — 사용자에게 이유를 보여 주려고 메시지에 싣는다(Reject).
                String reject = null, until = null, retry = null, busy = null, hl;
                for (int i = 0; i < 40 && (hl = readHeaderLine(in)) != null && !hl.isEmpty(); i++) {
                    int c = hl.indexOf(':');
                    if (c <= 0) continue;
                    String name = hl.substring(0, c).trim(), value = hl.substring(c + 1).trim();
                    if (name.equalsIgnoreCase("X-Reject")) reject = value;
                    else if (name.equalsIgnoreCase("X-Reject-Until")) until = value;
                    else if (name.equalsIgnoreCase("Retry-After")) retry = value;
                    else if (name.equalsIgnoreCase("X-Busy")) busy = value; // 방의 동시 협상 자리가 차서 기다리라는 429(rendezvous.go)
                }
                throw new IOException("handshake failed: " + statusLine
                        + (reject != null ? " reject=" + reject : "") + (until != null ? " until=" + until : "") + (retry != null ? " retry=" + retry : "") + (busy != null ? " busy=" + busy : ""));
            }
            String accept = null;
            String line;
            while ((line = readHeaderLine(in)) != null && !line.isEmpty()) {
                int c = line.indexOf(':');
                if (c > 0 && line.substring(0, c).trim().equalsIgnoreCase("Sec-WebSocket-Accept")) {
                    accept = line.substring(c + 1).trim();
                }
            }
            String expected = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-1")
                            .digest((key + WS_GUID).getBytes(StandardCharsets.ISO_8859_1)));
            if (!expected.equals(accept)) {
                throw new IOException("handshake failed: bad Sec-WebSocket-Accept");
            }

            s.setSoTimeout(readIdleTimeoutMs()); // 0이면 무한 대기
            socket = s;
            out = o;
            ok = true;
            if (readIdleTimeoutMs() > 0) SignalingRtt.track(this);
            // 방 목록은 채널×샤드마다 접속해서(최대 20개) 매번 찍으면 로그가 도배된다 — 경로는 debug로만 남긴다.
            // URL·메시지 원문은 남기지 않는다 — URL 에 방 코드·인증 토큰, 메시지에 상대 후보(IP)가 들어 있다.
            LOG.debug("[ws] connected");

            final InputStream fin = in;
            Thread reader = new Thread(() -> readLoop(fin), "signaling-ws-read");
            reader.setDaemon(true);
            reader.start();

            onConnected();
        } finally {
            if (!ok) {
                try { s.close(); } catch (IOException ignored) {}
            }
        }
    }

    // ── 수신 ──────────────────────────────────────────────────────────────────

    private void readLoop(InputStream in) {
        ByteArrayOutputStream fragment = new ByteArrayOutputStream();
        try {
            while (true) {
                int b0 = in.read();
                if (b0 < 0) break;
                int b1 = in.read();
                if (b1 < 0) break;

                boolean fin    = (b0 & 0x80) != 0;
                int     opcode = b0 & 0x0F;
                boolean masked = (b1 & 0x80) != 0;
                long    len    = b1 & 0x7F;
                if (len == 126) {
                    len = ((long) readByte(in) << 8) | readByte(in);
                } else if (len == 127) {
                    len = 0;
                    for (int i = 0; i < 8; i++) len = (len << 8) | readByte(in);
                }
                if (len < 0 || len > MAX_FRAME_BYTES) throw new IOException("frame too large: " + len);

                byte[] mask = masked ? readN(in, 4) : null;
                byte[] payload = readN(in, (int) len);
                if (mask != null) {
                    for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i & 3];
                }

                if (opcode == 0x8) {            // CLOSE
                    try { sendFrame(0x8, payload); } catch (IOException ignored) {}
                    break;
                } else if (opcode == 0x9) {     // PING → PONG
                    sendFrame(0xA, payload);
                } else if (opcode == 0xA) {     // PONG — 우리가 보낸 ping(sendPing)의 응답이면 RTT 표본
                    if (payload.length == Long.BYTES) {
                        SignalingRtt.record((System.nanoTime() - ByteBuffer.wrap(payload).getLong()) / 1_000_000);
                    }
                } else if (opcode == 0x1 || opcode == 0x2 || opcode == 0x0) {
                    fragment.write(payload);
                    if (fragment.size() > MAX_MESSAGE_BYTES) throw new IOException("message too large"); // 조각을 계속 이어 붙여 메모리를 채우지 못하게
                    if (fin) {
                        String msg = fragment.toString(StandardCharsets.UTF_8);
                        fragment.reset();
                        // type 필드가 없는 프로토콜(VILLAS 등)도 있으므로 항상 전달
                        String type = extractType(msg);
                        try {
                            onMessage(type != null ? type : "", msg);
                        } catch (Exception e) {
                            LOG.warn("[ws] onMessage handler error: {}", e.toString());
                        }
                    }
                }
                // 그 외 opcode는 무시
            }
        } catch (Exception e) {
            if (!closedByUser) LOG.warn("[ws] read error: {}", e.toString());
        } finally {
            closeSocket();
            notifyDisconnected();
        }
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new EOFException("stream closed");
        return b;
    }

    private static byte[] readN(InputStream in, int n) throws IOException {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new EOFException("stream closed");
            off += r;
        }
        return buf;
    }

    private static String readHeaderLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
        }
        if (c < 0 && b.size() == 0) return null;
        return b.toString(StandardCharsets.ISO_8859_1);
    }

    // ── 송신 ──────────────────────────────────────────────────────────────────

    /** raw JSON 문자열 직접 전송 */
    public void send(String json) {
        try {
            sendFrame(0x1, json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOG.warn("[ws] send failed: {}", e.toString());
        }
    }

    /** 보낸 시각을 실은 ping — 서버가 같은 내용으로 pong을 돌려준다(SignalingRtt 참고). */
    void sendPing() {
        try {
            sendFrame(0x9, ByteBuffer.allocate(Long.BYTES).putLong(System.nanoTime()).array());
        } catch (IOException ignored) {}
    }

    /** 클라이언트 프레임은 반드시 마스킹 (RFC 6455 §5.3) */
    private void sendFrame(int opcode, byte[] payload) throws IOException {
        OutputStream o = out;
        if (o == null) return;
        byte[] mask = new byte[4];
        RANDOM.nextBytes(mask);

        ByteArrayOutputStream frame = new ByteArrayOutputStream(payload.length + 14);
        frame.write(0x80 | opcode); // FIN=1
        int len = payload.length;
        if (len < 126) {
            frame.write(0x80 | len);
        } else if (len < 65536) {
            frame.write(0x80 | 126);
            frame.write((len >>> 8) & 0xFF);
            frame.write(len & 0xFF);
        } else {
            frame.write(0x80 | 127);
            for (int i = 7; i >= 0; i--) frame.write((int) ((long) len >>> (8 * i)) & 0xFF);
        }
        frame.write(mask, 0, 4);
        byte[] maskedPayload = new byte[payload.length];
        for (int i = 0; i < payload.length; i++) maskedPayload[i] = (byte) (payload[i] ^ mask[i & 3]);
        frame.write(maskedPayload, 0, maskedPayload.length);

        synchronized (writeLock) {
            o.write(frame.toByteArray());
            o.flush();
        }
    }

    // ── 종료 ──────────────────────────────────────────────────────────────────

    public void close() {
        closedByUser = true;
        try { sendFrame(0x8, new byte[]{0x03, (byte) 0xE8}); } catch (IOException ignored) {} // 1000 normal
        closeSocket();
    }

    private void closeSocket() {
        SignalingRtt.untrack(this);
        Socket s = socket;
        socket = null;
        out = null;
        if (s != null) {
            try { s.close(); } catch (IOException ignored) {}
        }
    }

    private void notifyDisconnected() {
        if (closedByUser || disconnectNotified) return;
        disconnectNotified = true;
        onDisconnected();
    }

    // ── 파싱 ──────────────────────────────────────────────────────────────────

    private String extractType(String json) {
        String key = "\"type\"";
        int idx = json.indexOf(key);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + key.length());
        if (colon < 0) return null;
        int start = json.indexOf('"', colon + 1);
        if (start < 0) return null;
        int end = json.indexOf('"', start + 1);
        if (end < 0) return null;
        return json.substring(start + 1, end);
    }

    /**
     * 수신 대기 한도(ms), 0이면 무한. 끊기면 재접속하는 오래 붙어 있는 연결(방 공지·방 목록·
     * 호스트 로비)만 {@link #LIVENESS_TIMEOUT_MS}로 켠다 — 반쯤 끊긴 연결을 조용히 붙들고
     * 있으면 방이 목록에서 사라지거나 아무도 입장 못 하는데 재접속도 안 일어난다.
     */
    protected int readIdleTimeoutMs() {
        return 0;
    }

    /** 업그레이드 요청 경로 — TCP 연결(=RTT 표본 기록) 직후에 정해진다. 경로에 RTT를 실어야 하는
     * 방 공지(PublicRoomAnnouncer)가 이 연결의 표본까지 반영하려고 덮어쓴다. */
    protected String requestPath(String path) {
        return path;
    }

    public abstract void onConnected();
    public abstract void onMessage(String type, String json);

    /** 연결이 비정상적으로 끊겼을 때 1회 호출 (close() 호출 시에는 미호출). 재접속용 훅. */
    public void onDisconnected() {}
}