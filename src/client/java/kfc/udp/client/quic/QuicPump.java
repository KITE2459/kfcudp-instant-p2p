package kfc.udp.client.quic;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * TCP 소켓 ↔ QUIC 스트림 양방향 복사.
 * <p>
 * <b>배칭 계층이 없다.</b> 예전 WebRTC 경로에는 {@code BatchPipe}가 있었다 — DataChannel은 메시지 API라
 * 256KB 상한(libwebrtc max-message-size)이 있었고, 그 상한 안에서 처리량을 내려고 배칭·워터마크·
 * writev 묶음이 필요했다. QUIC 스트림은 그냥 바이트 스트림이고 배압은 QUIC 흐름 제어가 처리하므로
 * {@code read} / {@code write} 루프면 끝이다. 계층 하나가 통째로 사라진 것이라 다시 넣지 말 것.
 */
final class QuicPump {

    private static final Logger LOG = LoggerFactory.getLogger("quic-pump");

    /** 64KB — TCP 소켓 버퍼에 있는 만큼을 한 번에 퍼오기에 충분하다. */
    private static final int BUF = 64 * 1024;

    private QuicPump() {}

    /**
     * 접속자 → 방장 방향의 속도 상한(토큰 버킷). 마크 접속자가 방장에게 보내는 건 이동·채팅 같은 작은 패킷뿐이라 평소엔 초당 수십 KB 이하이다 —
     * 채팅·패킷을 퍼붓는 접속자가 방장 PC 의 회선·CPU 를 먹지 못하게 한다. 한도를 넘으면 <b>읽기를 잠깐 멈춘다</b>(QUIC 흐름 제어가 상대의
     * 전송을 늦춘다). 1분 중 {@code maxBlockedMs} 넘게 막혀 있으면 퍼붓는 것으로 보고 {@code onFlood} 를 부른 뒤 끊는다.
     * 연결 하나의 모든 스트림이 한 인스턴스를 같이 쓴다.
     */
    static final class Throttle {
        private final double rate, burst;
        private final long maxBlockedNanos;
        private final Runnable onFlood;
        private double tokens;
        private long last = System.nanoTime(), windowStart = last, blockedNanos;

        Throttle(double bytesPerSec, double burstBytes, long maxBlockedMs, Runnable onFlood) {
            this.rate = bytesPerSec;
            this.burst = burstBytes;
            this.tokens = burstBytes;
            this.maxBlockedNanos = maxBlockedMs * 1_000_000L;
            this.onFlood = onFlood;
        }

        /** n 바이트를 쓰기 전에 부른다 — 모자라면 그만큼 재운다. 퍼붓는 걸로 판정되면 IOException. */
        void take(int n) throws IOException {
            long wait;
            synchronized (this) {
                long now = System.nanoTime();
                tokens = Math.min(burst, tokens + (now - last) / 1e9 * rate);
                last = now;
                if (now - windowStart > 60_000_000_000L) { windowStart = now; blockedNanos = 0; }
                tokens -= n;
                if (tokens >= 0) return;
                wait = (long) (-tokens / rate * 1e9);
                blockedNanos += wait;
                if (blockedNanos > maxBlockedNanos) {
                    if (onFlood != null) onFlood.run();
                    throw new IOException("flood");
                }
            }
            try {
                Thread.sleep(wait / 1_000_000L, (int) (wait % 1_000_000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted");
            }
        }
    }

    /**
     * 두 방향을 각자 스레드에서 돌리고 <b>어느 쪽이든 끝나면 양쪽을 닫는다</b> —
     * 한쪽만 닫으면 반대편 스레드가 영원히 read에 걸려 남는다.
     *
     * @param label   로그용 꼬리표(sid 등). 실제 IP는 넣지 말 것.
     * @param onClose 양쪽이 닫힌 뒤 한 번 실행된다(방향마다 불리므로 멱등이어야 한다). null 허용.
     */
    static void wire(Socket tcp, InputStream quicIn, OutputStream quicOut, String label, Runnable onClose) {
        wire(tcp, quicIn, quicOut, label, onClose, null);
    }

    /** @param upThrottle 접속자 → 방장(QUIC → TCP) 방향 속도 상한. null 이면 제한 없음(접속자 쪽은 쓰지 않는다). */
    static void wire(Socket tcp, InputStream quicIn, OutputStream quicOut, String label, Runnable onClose, Throttle upThrottle) {
        Runnable closeBoth = () -> {
            try { tcp.close(); } catch (IOException ignored) {}
            try { quicOut.close(); } catch (IOException ignored) {}
            try { quicIn.close(); } catch (IOException ignored) {}
            if (onClose != null) onClose.run();
        };
        // 터널이 끝난 이유를 한 줄 남긴다 — 먼저 끝난 쪽만(나머지는 그 여파다). "연결 끊김" 제보에서 어느 쪽이 먼저 닫았는지 로그만으로 가리려는 것이다.
        final long start = System.nanoTime();
        final java.util.concurrent.atomic.AtomicBoolean reported = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.function.BiConsumer<String, IOException> ended = (name, e) -> {
            if (!reported.compareAndSet(false, true)) return;
            boolean fromGame = name.endsWith("-up"); // up = 마크 → 터널 방향을 읽던 쪽. 여기서 끝났으면 마크(게임) 쪽 소켓이 먼저 닫힌 것이다
            LOG.info("[pump] {} 터널 종료 — 먼저 끝난 쪽: {}, 사유: {}, 유지 {}초", label,
                    fromGame ? "게임(마크) 쪽" : "터널 건너편(방장·경로) 쪽",
                    e == null ? "정상 종료" : describe(e),
                    String.format("%.1f", (System.nanoTime() - start) / 1e9));
        };
        spawn(label + "-up", () -> copy(tcp.getInputStream(), quicOut, null), closeBoth, ended);
        spawn(label + "-down", () -> copy(quicIn, tcp.getOutputStream(), upThrottle), closeBoth, ended);
    }

    /** 예외를 짧게 — 주소가 섞여 있으면 가린다(로그에 상대 IP 를 남기지 않는다). */
    static String describe(IOException e) {
        String m = String.valueOf(e.getMessage()).replaceAll("\\b\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?\\b", "<ip>");
        if (m.length() > 80) m = m.substring(0, 80);
        return e.getClass().getSimpleName() + (m.equals("null") ? "" : ": " + m);
    }

    private interface Body { void run() throws IOException; }

    private static void spawn(String name, Body body, Runnable onEnd, java.util.function.BiConsumer<String, IOException> ended) {
        Thread t = new Thread(() -> {
            IOException err = null;
            try {
                body.run();
            } catch (IOException e) {
                err = e;
                LOG.debug("[pump] {} 종료: {}", name, e.getMessage());
            } finally {
                ended.accept(name, err);
                onEnd.run();
            }
        }, "quic-" + name);
        t.setDaemon(true);
        t.start();
    }

    private static void copy(InputStream in, OutputStream out, Throttle throttle) throws IOException {
        byte[] buf = new byte[BUF];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (throttle != null) throttle.take(n);
            out.write(buf, 0, n);
            // kwik 의 스트림 flush 는 no-op 이다(StreamOutputStreamImpl: "sends data as soon as
            // possible"). 즉 모아 두는 계층이 없어 지연이 붙지 않는다 — 스트림 규약상 남겨 둔다.
            out.flush();
        }
    }
}
