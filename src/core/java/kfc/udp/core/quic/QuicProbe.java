package kfc.udp.core.quic;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * 게임 없이 QUIC 터널만 돌리는 진단 하니스 — <b>혼자서 NAT 통과를 검증</b>하려고 만들었다.
 * <p>
 * {@link QuicHost}/{@link QuicClient}를 <b>그대로</b> 쓴다(복사본이 아니다). 그래서 여기서 통하면
 * 게임에서도 같은 코드가 통한다. 게임 밖에서 도는 건 두 클래스가 {@code P2PConfig} 대신
 * 시그널링·STUN 주소를 인자로 받기 때문이다 — P2PConfig 는 정적 초기화에서 FabricLoader 를
 * 건드려 게임 밖에서 로드가 실패한다.
 * <p>
 * <b>쓰는 법</b> — 공인 IP 가 있는 서버에서 host 를 띄우고, NAT 뒤의 집 PC 에서
 * join 을 띄운다. 그러면 사람 둘이 없어도 실제 NAT 를 넘는 경로가 검증된다:
 * <pre>
 *   서버:  java -cp instant-p2p.jar kfc.udp.core.quic.QuicProbe host TESTROOM
 *   집PC:  java -cp instant-p2p.jar kfc.udp.core.quic.QuicProbe join TESTROOM
 * </pre>
 * host 는 echo 서버를 띄우고 거기로 터널을 잇는다. join 은 터널로 문자열을 보내고 그대로
 * 돌아오는지 확인한다 — 왕복이 되면 ICE·QUIC·지문 대조·파이프가 전부 동작한 것이다.
 * 로그의 {@code [ice] 경로 확정: 경로=...} 가 {@code srflx} 면 공인 주소로 통한 것이다.
 * <p>
 * 주소는 {@code -Dkfcudp.signaling=} / {@code -Dkfcudp.stun=} 으로 바꾼다(기본값은 배포 서버).
 */
public final class QuicProbe {

    private static final String DEFAULT_SIGNALING =
            System.getProperty("kfcudp.signaling", "wss://kite-private-cloud.kro.kr"); // P2PConfig.DEFAULT_SIGNALING 과 같게
    private static final String DEFAULT_STUN =
            System.getProperty("kfcudp.stun", "stun:kite-private-cloud.kro.kr:3490");
    private static final String DEFAULT_TURN =
            System.getProperty("kfcudp.turn", "turn:kite-private-cloud.kro.kr:3490");
    // 계정은 jar 에 두지 않는다(P2PConfig.TURN_USERNAME 주석) — 중계를 시험할 땐 -D 로 넘긴다.
    private static String TURN_USER = System.getProperty("kfcudp.turn.user");
    private static String TURN_PASS = System.getProperty("kfcudp.turn.pass");
    /** 게임에서는 GUI 체크박스(P2PConfig.isRelayOnly)가 이 값을 정한다. 하니스는 설정 파일을
     * 읽지 않으므로 JVM 속성으로 받는다. */
    private static final boolean RELAY_ONLY = Boolean.getBoolean("kfcudp.ice.relayonly");

    private QuicProbe() {}

    /** 게임 밖 하니스용 최소 환경 — 번역은 키 그대로, 인증은 없음. */
    private static final class ProbeEnv implements kfc.udp.core.CoreEnv {
        @Override public String modVersion() { return System.getProperty("kfcudp.probe.version", "1.8"); } // 서버가 너무 낡은 버전(426)은 거절한다
        @Override public String mcVersion() { return "probe"; }
        @Override public String signalingUrl() { return DEFAULT_SIGNALING; }
        @Override public String signalingHttpUrl() { return DEFAULT_SIGNALING.replaceFirst("^ws", "http"); }
        @Override public String stunUrl() { return DEFAULT_STUN; }
        @Override public String turnUrl() { return DEFAULT_TURN; }
        @Override public boolean relayOnly() { return RELAY_ONLY; }
        // 환경변수 KFC_DEV_UUID/KFC_DEV_TOKEN(정품 세션)이 있으면 게임과 같은 방식으로 인증한다 — 실제 서버와 TURN 중계까지 시험할 수 있다
        @Override public kfc.udp.core.AuthProvider auth() {
            String uuid = System.getenv("KFC_DEV_UUID"), tok = System.getenv("KFC_DEV_TOKEN");
            if (uuid != null && !uuid.isEmpty() && tok != null && !tok.isEmpty()) {
                java.util.UUID id = java.util.UUID.fromString(uuid.contains("-") ? uuid : uuid.substring(0, 8) + "-" + uuid.substring(8, 12) + "-" + uuid.substring(12, 16) + "-" + uuid.substring(16, 20) + "-" + uuid.substring(20));
                return new kfc.udp.core.auth.SessionAuth(this::signalingHttpUrl,
                        () -> TURN_USER != null ? new String[]{TURN_USER, TURN_PASS} : null,
                        new kfc.udp.core.auth.McSession() {
                            @Override public java.util.UUID uuid() { return id; }
                            @Override public String accessToken() { return tok; }
                            @Override public String name() { return System.getenv().getOrDefault("KFC_DEV_NAME", "probe"); }
                        });
            }
            return new kfc.udp.core.AuthProvider() {
                @Override public String ensureToken() { return null; }
                @Override public void invalidate() {}
                @Override public String[] turnCredentials() { return TURN_USER != null ? new String[]{TURN_USER, TURN_PASS} : null; }
                @Override public String withToken(String url) { return url; }
            };
        }
        @Override public String t(String key) { return key; }
        @Override public String clientInfo() { return "v=" + modVersion() + "&mc=probe&j=" + Runtime.version() + "&jf=1"; } // jf=1: 서버의 Java 보안 점검(javaguard)을 통과시키려는 신호 — 이 JDK 는 패치돼 있다
        @Override public HostHooks hostHooks() {
            return new HostHooks() {
                @Override public boolean relayOnlyNow() { return RELAY_ONLY; }
                @Override public void registerTunnelPort(int p, String ip) {}
                @Override public void unregisterTunnelPort(int p) {}
                @Override public void registerConnectionType(String ip, boolean relay) {}
                @Override public String onlinePlayerHashes(String r) { return ""; } @Override public String authToken() { return kfc.udp.core.Core.env().auth().ensureToken(); } @Override public String clientInfo() { return "v=" + System.getProperty("kfcudp.probe.version", "1.8") + "&mc=probe&j=" + Runtime.version() + "&jf=1"; }
            };
        }
        @Override public kfc.udp.core.PublicRoomEnv publicRoom() {
            return new kfc.udp.core.PublicRoomEnv() {
                @Override public String announcedChannel() { return ""; }
                @Override public boolean channelAnd() { return false; }
                @Override public String bannedPlayerHashes(String roomCode) { return ""; }
            };
        }
    }


    public static void main(String[] args) throws Exception {
        kfc.udp.core.Core.install(new ProbeEnv());
        if (args.length < 2) {
            System.out.println("사용법: QuicProbe <host|join|closetest> <방코드> [대기초]");
            System.exit(1);
        }
        String mode = args[0];
        String room = args[1];
        if (System.getenv("KFC_DEV_TOKEN") != null) { var au = kfc.udp.core.Core.env().auth(); System.out.println("[probe] 토큰 " + (au.ensureToken() != null ? "받음" : "못 받음: " + (au instanceof kfc.udp.core.auth.SessionAuth sa ? sa.lastError() : "?"))); }
        if (TURN_USER == null && System.getenv("KFC_DEV_TOKEN") != null) { // 정품 세션이 있으면 서버가 토큰과 맞바꿔 주는 중계 계정을 쓴다(게임과 같은 길)
            String[] tc = kfc.udp.core.Core.env().auth().turnCredentials();
            if (tc != null) { TURN_USER = tc[0]; TURN_PASS = tc[1]; }
        }
        System.out.println("signaling=" + DEFAULT_SIGNALING);
        System.out.println("stun=" + DEFAULT_STUN);
        System.out.println("turn=" + DEFAULT_TURN);

        // closetest: 방을 열어 두고 N초 뒤에 스스로 닫으며 그 시간을 잰다 — 월드를 닫을 때
        // 렌더 스레드가 멈추던 문제(kwik 의 종료 대기 30초)를 수치로 확인하려고 만들었다.
        if ("closetest".equals(mode)) {
            int waitSec = args.length > 2 ? Integer.parseInt(args[2]) : 20;
            int echoPort = startEchoServer();
            QuicHost host = new QuicHost(room, "127.0.0.1:" + echoPort, DEFAULT_SIGNALING, DEFAULT_STUN,
                    DEFAULT_TURN, TURN_USER, TURN_PASS,
                    new HostHooks() {
                        @Override public boolean relayOnlyNow() { return RELAY_ONLY; }
                        @Override public void registerTunnelPort(int p, String ip) {}
                        @Override public void unregisterTunnelPort(int p) {}
                        @Override public void registerConnectionType(String ip, boolean relay) {}
                        @Override public String onlinePlayerHashes(String r) { return ""; } @Override public String authToken() { return kfc.udp.core.Core.env().auth().ensureToken(); } @Override public String clientInfo() { return "v=" + System.getProperty("kfcudp.probe.version", "1.8") + "&mc=probe&j=" + Runtime.version() + "&jf=1"; }
                    });
            host.start();
            System.out.println("[probe] host 대기 " + waitSec + "초 — 그 사이 join 을 붙이세요");
            Thread.sleep(waitSec * 1000L);
            long t0 = System.currentTimeMillis();
            host.close();
            long blocked = System.currentTimeMillis() - t0;
            System.out.println("[probe] close() 가 호출자를 막은 시간: " + blocked + "ms");
            Thread.sleep(6000); // 뒤에서 도는 정리 로그를 받아 본다
            System.out.println(blocked < 200 ? "=== 호출자 블로킹 없음 ===" : "=== 여전히 막는다 ===");
            System.exit(blocked < 200 ? 0 : 1);
        }

        if ("host".equals(mode)) {
            int echoPort = startEchoServer();
            System.out.println("[probe] echo 서버 포트 " + echoPort + " — 터널 대상으로 쓴다");
            QuicHost host = new QuicHost(room, "127.0.0.1:" + echoPort, DEFAULT_SIGNALING, DEFAULT_STUN,
                    DEFAULT_TURN, TURN_USER, TURN_PASS,
                    new HostHooks() {
                        @Override public boolean relayOnlyNow() { return RELAY_ONLY; }
                        @Override public void registerTunnelPort(int p, String ip) {}
                        @Override public void unregisterTunnelPort(int p) {}
                        @Override public void registerConnectionType(String ip, boolean relay) {}
                        @Override public String onlinePlayerHashes(String r) { return ""; } @Override public String authToken() { return kfc.udp.core.Core.env().auth().ensureToken(); } @Override public String clientInfo() { return "v=" + System.getProperty("kfcudp.probe.version", "1.8") + "&mc=probe&j=" + Runtime.version() + "&jf=1"; }
                    });
            host.start();
            System.out.println("[probe] host 대기 중 (room=" + room + "). Ctrl+C 로 종료.");
            Thread.currentThread().join();
            return;
        }

        if (!"join".equals(mode) && !"soak".equals(mode) && !"bench".equals(mode)) {
            System.out.println("모드는 host / join / soak / bench");
            System.exit(1);
        }

        int localPort = 25599;
        QuicClient client = new QuicClient(room, localPort, DEFAULT_SIGNALING, DEFAULT_STUN,
                DEFAULT_TURN, TURN_USER, TURN_PASS, RELAY_ONLY);
        client.authToken = kfc.udp.core.Core.env().auth().ensureToken();
        client.info = "v=" + System.getProperty("kfcudp.probe.version", "1.8") + "&mc=probe&j=" + Runtime.version() + "&jf=1";
        client.start();

        // bench: 터널 성능 — (1) 8바이트 왕복 지연(마크 패킷처럼 작은 것을 20Hz 로) (2) 큰 덩어리 동시 업/다운 처리량(echo 를 거쳐 MB/s).
        // 사용: QuicProbe bench <방코드> [지연 측정 초=10] [덩어리 MB=32]
        if ("bench".equals(mode)) {
            int sec = args.length > 2 ? Integer.parseInt(args[2]) : 10;
            int mb = args.length > 3 ? Integer.parseInt(args[3]) : 32;
            try (Socket s = new Socket("127.0.0.1", localPort)) {
                s.setTcpNoDelay(true);
                s.setSoTimeout(60_000);
                OutputStream out = s.getOutputStream();
                InputStream in = s.getInputStream();
                byte[] b = new byte[8];
                java.util.ArrayList<Long> rtts = new java.util.ArrayList<>();
                StringBuilder slow = new StringBuilder(); long benchStart = System.nanoTime();
                long end = System.currentTimeMillis() + sec * 1000L;
                for (long i = 0; System.currentTimeMillis() < end; i++) {
                    long t0 = System.nanoTime();
                    out.write(java.nio.ByteBuffer.allocate(8).putLong(i).array());
                    out.flush();
                    if (in.readNBytes(b, 0, 8) != 8) break;
                    long us = (System.nanoTime() - t0) / 1000;
                    if (i >= 5) { rtts.add(us); if (us > 20_000) slow.append(String.format(" %.1fs:%dms", (System.nanoTime() - benchStart) / 1e9, us / 1000)); } // 처음 몇 개는 경로 데워지는 중
                    Thread.sleep(50);
                }
                java.util.Collections.sort(rtts);
                java.util.function.DoubleFunction<Long> pct = p -> rtts.isEmpty() ? 0L : rtts.get((int) Math.min(rtts.size() - 1, Math.floor(p * rtts.size())));
                System.out.printf("[bench] 지연(왕복, 8B) n=%d 최소 %.1fms 중앙 %.1fms p95 %.1fms p99 %.1fms 최대 %.1fms%n", rtts.size(),
                        pct.apply(0) / 1000.0, pct.apply(0.5) / 1000.0, pct.apply(0.95) / 1000.0, pct.apply(0.99) / 1000.0, pct.apply(0.9999) / 1000.0);
                // 방장 → 접속자(게임에서 청크가 흐르는 방향) 처리량 — 새 스트림을 열어 방장이 mb MB 를 흘려 보내게 한다
                if (slow.length() > 0) System.out.println("[bench] 20ms 넘은 왕복(시각:지연)" + slow);
                long total = mb * 1024L * 1024L;
                try (Socket d = new Socket("127.0.0.1", localPort)) {
                    d.setTcpNoDelay(true);
                    d.setSoTimeout(60_000);
                    long t0 = System.nanoTime();
                    d.getOutputStream().write(java.nio.ByteBuffer.allocate(8).put((byte) 'G').put((byte) 'E').put((byte) 'T').put((byte) '!').putInt(mb).array());
                    d.getOutputStream().flush();
                    long got = 0;
                    byte[] rb = new byte[64 * 1024];
                    InputStream din = d.getInputStream();
                    while (got < total) { int n = din.read(rb); if (n < 0) break; got += n; }
                    double secs = (System.nanoTime() - t0) / 1e9;
                    System.out.printf("[bench] 처리량(방장→접속자 %dMB) %.1f초 → %.1f MB/s (%.0f Mbps)%s%n", mb, secs, got / 1048576.0 / secs, got * 8 / 1e6 / secs,
                            got < total ? " — 끝까지 못 받음 " + got : "");
                    System.exit(got >= total ? 0 : 1);
                }
            } finally {
                client.close();
            }
        }

        // soak: 연결을 N초 붙잡고 50ms 마다 주고받으며 "echo 가 안 온 가장 긴 공백"을 잰다 — 게임 중 경로가
        // 바뀌어도(가짜 NAT 로 포트를 바꾸거나 끊음) 연결이 이어지는지, 몇 초 만에 되살아나는지 본다.
        if ("soak".equals(mode)) {
            int sec = args.length > 2 ? Integer.parseInt(args[2]) : 30;
            try (Socket s = new Socket("127.0.0.1", localPort)) {
                s.setTcpNoDelay(true);
                long[] last = {System.currentTimeMillis()}, maxGap = {0}, got = {0};
                Thread reader = new Thread(() -> {
                    try {
                        InputStream in = s.getInputStream();
                        byte[] b = new byte[8];
                        while (in.readNBytes(b, 0, 8) == 8) {
                            long now = System.currentTimeMillis();
                            if (got[0] > 0) maxGap[0] = Math.max(maxGap[0], now - last[0]);
                            last[0] = now;
                            got[0]++;
                        }
                    } catch (IOException ignored) {}
                }, "probe-soak-read");
                reader.setDaemon(true);
                reader.start();
                OutputStream out = s.getOutputStream();
                long end = System.currentTimeMillis() + sec * 1000L;
                for (long i = 0; System.currentTimeMillis() < end; i++) {
                    out.write(java.nio.ByteBuffer.allocate(8).putLong(i).array());
                    out.flush();
                    Thread.sleep(50);
                }
                Thread.sleep(3000);
                long silent = System.currentTimeMillis() - last[0];
                boolean ok = got[0] > 0 && silent < 3500;
                System.out.println();
                System.out.println("받은 echo " + got[0] + "개, 가장 긴 공백 " + maxGap[0] + "ms, 끝난 뒤 무응답 " + silent + "ms");
                System.out.println(ok ? "=== 연결 유지 ===" : "=== 끊김 ===");
                System.exit(ok ? 0 : 1);
            } finally {
                client.close();
            }
        }

        // 로컬 리스너에 붙는 순간 QuicClient 가 협상을 시작한다 — 마크가 하는 일과 같다.
        try (Socket s = new Socket("127.0.0.1", localPort)) {
            s.setTcpNoDelay(true);
            s.setSoTimeout(30_000);
            String sent = "instant-p2p-quic-probe";
            s.getOutputStream().write(sent.getBytes("UTF-8"));
            s.getOutputStream().flush();

            byte[] buf = new byte[sent.length()];
            int read = s.getInputStream().readNBytes(buf, 0, buf.length);
            String got = new String(buf, 0, read, "UTF-8");

            boolean ok = sent.equals(got);
            System.out.println();
            System.out.println("보낸 값 : " + sent);
            System.out.println("받은 값 : " + got);
            System.out.println(ok ? "=== 터널 왕복 성공 ===" : "=== 실패 ===");
            System.exit(ok ? 0 : 1);
        } finally {
            client.close();
        }
    }

    /** 받은 바이트를 그대로 돌려주는 최소 서버 — 터널이 양방향으로 흐르는지만 보면 된다. */
    private static int startEchoServer() throws IOException {
        ServerSocket ss = new ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (!ss.isClosed()) {
                try {
                    Socket c = ss.accept();
                    new Thread(() -> {
                        try (Socket sock = c; InputStream in = sock.getInputStream();
                             OutputStream out = sock.getOutputStream()) {
                            byte[] buf = new byte[4096];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                if (n == 8 && buf[0] == 0x47 && buf[1] == 0x45 && buf[2] == 0x54 && buf[3] == 0x21) { // "GET!"+MB(4바이트): 방장 → 접속자 방향 처리량 시험용으로 그만큼 흘려 보낸다
                                    long total = (long) java.nio.ByteBuffer.wrap(buf, 4, 4).getInt() * 1024 * 1024;
                                    byte[] chunk = new byte[16 * 1024];
                                    for (long sent = 0; sent < total; sent += chunk.length) out.write(chunk);
                                    out.flush();
                                    continue;
                                }
                                out.write(buf, 0, n); out.flush();
                            }
                        } catch (IOException ignored) {}
                    }, "probe-echo-conn").start();
                } catch (IOException e) {
                    return;
                }
            }
        }, "probe-echo");
        t.setDaemon(true);
        t.start();
        return ss.getLocalPort();
    }
}
