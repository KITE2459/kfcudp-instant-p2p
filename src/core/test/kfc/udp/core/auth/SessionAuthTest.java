package kfc.udp.core.auth;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SessionAuthTest {
    /** authlib 의 예외는 코어에 없어 이름으로 본다(SessionAuth.joinFailure). */
    static final class InvalidCredentialsException extends RuntimeException {}

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private volatile String accessToken = "old";

    @BeforeEach
    void start() throws Exception {
        TestEnv.install();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", x -> {
            requests.add(x.getRequestURI().getPath());
            boolean challenge = x.getRequestURI().getPath().endsWith("/challenge");
            byte[] body = (challenge ? "{\"challenge\":\"c\"}" : "{}").getBytes();
            x.sendResponseHeaders(challenge ? 200 : 401, body.length);
            x.getResponseBody().write(body);
            x.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private SessionAuth auth() {
        McSession session = new McSession() {
            @Override public UUID uuid() { return new UUID(1, 2); }
            @Override public String accessToken() { return accessToken; }
            @Override public String name() { return "Tester"; }
            @Override public void joinServer(UUID id, String token, String serverId) { throw new InvalidCredentialsException(); }
        };
        return new SessionAuth(() -> "http://127.0.0.1:" + server.getAddress().getPort(), () -> null, session);
    }

    @Test
    void 거절되면_대기_시간_동안_서버에_다시_묻지_않는다() {
        SessionAuth a = auth();
        assertNull(a.ensureToken());
        int first = requests.size();
        assertEquals("relogin", a.failure());
        assertNull(a.ensureToken());
        assertNull(a.turnCredentials()); // 401 벌점이 되는 중계 계정 요청도 보내지 않는다
        assertEquals(first, requests.size());
        assertEquals("relogin", a.failure());

        accessToken = "new"; // 다시 로그인했으면 바로 묻는다
        assertNull(a.ensureToken());
        assertTrue(requests.size() > first);
    }
}
