package kfc.udp.core.auth;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 정품 로그인 자체 시험 — 가짜 마이크로소프트·Xbox·마인크래프트 서버를 로컬에 띄워 {@link MsLogin}·{@link ServerAccount}·{@link TokenStore} 의
 * 로그인·갱신(토큰 회전 포함)·만료·오류 경로를 실제 계정이나 Mojang 승인 없이 확인한다. {@code gradlew :core:loginProbe} — 끝에 ALL OK 가 나와야 한다.
 */
public final class MsLoginProbe {
    private MsLoginProbe() {}

    // ── 가짜 서버의 상태(시나리오마다 바꾼다) ──
    static volatile int pendingBeforeOk;      // 로그인 완료 전에 authorization_pending 을 돌려줄 횟수
    static volatile boolean slowDown;         // 한 번 slow_down 을 돌려준다
    static volatile int deviceExpiresIn;
    static volatile boolean refreshInvalid;   // 갱신 요청을 invalid_grant 로 거절
    static volatile long xstsErr;              // 0 이면 정상
    static volatile boolean mcForbidden;      // login_with_xbox 403(앱 승인 없음)
    static volatile boolean noGame;           // 프로필 404
    static volatile long mcExpiresIn;
    static final AtomicInteger refreshCalls = new AtomicInteger();
    static final AtomicInteger issued = new AtomicInteger();
    static volatile String lastIssuedRefresh = "";

    static void reset() {
        pendingBeforeOk = 0; slowDown = false; deviceExpiresIn = 900; refreshInvalid = false; xstsErr = 0;
        mcForbidden = false; noGame = false; mcExpiresIn = 86400; refreshCalls.set(0);
    }

    public static void main(String[] args) throws Exception {
        HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        srv.createContext("/login/devicecode", ex -> send(ex, 200, "{\"device_code\":\"dc\",\"user_code\":\"ABCD1234\",\"verification_uri\":\"https://example.test/link\",\"interval\":1,\"expires_in\":" + deviceExpiresIn + "}"));
        srv.createContext("/login/token", MsLoginProbe::token);
        srv.createContext("/xbl", ex -> send(ex, 200, "{\"Token\":\"xbl\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs1\"}]}}"));
        srv.createContext("/xsts", ex -> {
            if (xstsErr != 0) send(ex, 401, "{\"XErr\":" + xstsErr + "}");
            else send(ex, 200, "{\"Token\":\"xsts\",\"DisplayClaims\":{\"xui\":[{\"uhs\":\"uhs1\"}]}}");
        });
        srv.createContext("/mc/authentication/login_with_xbox", ex -> {
            if (mcForbidden) send(ex, 403, "{\"path\":\"/authentication/login_with_xbox\",\"error\":\"FORBIDDEN\",\"errorMessage\":\"Invalid app registration, see https://aka.ms/AppRegInfo for more information\"}");
            else send(ex, 200, "{\"access_token\":\"mc-at-" + issued.incrementAndGet() + "\",\"expires_in\":" + mcExpiresIn + "}");
        });
        srv.createContext("/mc/minecraft/profile", ex -> {
            if (noGame) send(ex, 404, "{\"error\":\"NOT_FOUND\"}");
            else send(ex, 200, "{\"id\":\"069a79f444e94726a5befca90e38aaf5\",\"name\":\"Notch\"}");
        });
        srv.start();
        String base = "http://127.0.0.1:" + srv.getAddress().getPort();
        System.setProperty("kfcudp.ms.login", base + "/login/");
        System.setProperty("kfcudp.ms.xbl", base + "/xbl");
        System.setProperty("kfcudp.ms.xsts", base + "/xsts");
        System.setProperty("kfcudp.ms.mc", base + "/mc");
        System.setProperty("user.home", Files.createTempDirectory("loginprobe-home").toString()); // 키 파일이 진짜 홈에 생기지 않게
        try {
            run();
            System.out.println("ALL OK");
        } finally {
            srv.stop(0);
        }
    }

    private static void run() throws Exception {
        String sid = "11111111-1111-1111-1111-111111111111";
        String cid = "test-client";

        // 1) 정상 로그인(대기 1번 + slow_down 1번) → 저장 → 다른 인스턴스가 읽는다
        reset(); pendingBeforeOk = 1; slowDown = true;
        Path dir = Files.createTempDirectory("loginprobe");
        ServerAccount a = new ServerAccount(dir, sid, () -> cid);
        check(!a.loggedIn(), "처음엔 로그인 안 한 상태");
        login(a, cid);
        check(a.loggedIn() && "Notch".equals(a.name()), "로그인하면 계정이 채워진다");
        check("069a79f4-44e9-4726-a5be-fca90e38aaf5".equals(String.valueOf(a.uuid())), "uuid 에 대시가 붙는다");
        check(Files.exists(dir.resolve("account.dat")), "암호화 파일이 생겼다");
        check(!new String(Files.readAllBytes(dir.resolve("account.dat")), StandardCharsets.ISO_8859_1).contains("rt-"), "갱신 토큰이 평문으로 없다");
        check(a.accessToken() != null && refreshCalls.get() == 0, "방금 받은 토큰은 갱신 없이 쓴다");

        // 2) 재시작(새 인스턴스) → 갱신으로 토큰을 받고, 회전한 갱신 토큰이 다시 저장된다
        ServerAccount b = new ServerAccount(dir, sid, () -> cid);
        check(b.loggedIn() && "Notch".equals(b.name()), "다시 읽으면 로그인 상태가 이어진다");
        check(b.accessToken() != null && refreshCalls.get() == 1, "재시작 뒤 첫 토큰은 갱신으로 받는다");
        ServerAccount c = new ServerAccount(dir, sid, () -> cid);
        check(c.accessToken() != null, "회전한 갱신 토큰이 저장돼 있어 한 번 더 갱신된다(옛 토큰은 거절되는 서버)");
        check(refreshCalls.get() == 2, "갱신 횟수 확인");
        check(c.accessToken() != null && refreshCalls.get() == 2, "만료 전에는 다시 갱신하지 않는다");

        // 3) 곧 만료되는 토큰(200초)은 쓸 때마다 갱신을 시도한다
        reset(); mcExpiresIn = 200;
        Path d3 = Files.createTempDirectory("loginprobe");
        ServerAccount e = new ServerAccount(d3, sid, () -> cid);
        login(e, cid);
        e.accessToken(); e.accessToken();
        check(refreshCalls.get() == 2, "만료 5분 전부터는 쓸 때마다 갱신한다");

        // 4) 갱신이 거절되면: 아직 유효한 토큰은 그대로, 이미 만료됐으면 null — 로그인 상태는 유지(재로그인 안내용)
        refreshInvalid = true; mcExpiresIn = 200;
        check(e.accessToken() != null, "갱신이 거절돼도 만료 전 토큰은 돌려준다");
        reset(); mcExpiresIn = -10; refreshInvalid = false;
        Path d4 = Files.createTempDirectory("loginprobe");
        ServerAccount f = new ServerAccount(d4, sid, () -> cid);
        login(f, cid);
        refreshInvalid = true;
        check(f.accessToken() == null && f.loggedIn(), "만료됐고 갱신도 거절되면 null, 로그인 상태는 남는다");

        // 5) 오류 문구
        reset(); xstsErr = 2148916233L;
        expectFail(() -> { login(new ServerAccount(Files.createTempDirectory("lp"), sid, () -> cid), cid); }, "2148916233", "XSTS 거절은 XErr 를 보여 준다");
        reset(); mcForbidden = true;
        expectFail(() -> login(new ServerAccount(Files.createTempDirectory("lp"), sid, () -> cid), cid), "aka.ms/AppRegInfo", "앱 승인 없음(403)은 승인 안내를 붙인다");
        reset(); noGame = true;
        expectFail(() -> login(new ServerAccount(Files.createTempDirectory("lp"), sid, () -> cid), cid), "자바 에디션", "게임이 없는 계정은 이유를 알려 준다");
        reset(); deviceExpiresIn = 1; pendingBeforeOk = 5;
        expectFail(() -> login(new ServerAccount(Files.createTempDirectory("lp"), sid, () -> cid), cid), "제한 시간", "디바이스 코드가 만료되면 알려 준다");

        // 6) 로그아웃 — 암호문이 지워진다
        a.logout();
        check(!a.loggedIn() && !Files.exists(dir.resolve("account.dat")), "로그아웃하면 암호문이 지워진다");
        check(!new ServerAccount(dir, sid, () -> cid).loggedIn(), "다시 읽어도 로그인 상태가 아니다");
    }

    // ── 가짜 토큰 엔드포인트 ──
    private static void token(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (body.contains("grant_type=refresh_token")) {
            refreshCalls.incrementAndGet();
            String sent = java.net.URLDecoder.decode(body.replaceAll(".*refresh_token=([^&]*).*", "$1"), StandardCharsets.UTF_8);
            if (refreshInvalid || !sent.equals(lastIssuedRefresh)) { send(ex, 400, "{\"error\":\"invalid_grant\",\"error_description\":\"revoked or rotated\"}"); return; }
            send(ex, 200, grant());
            return;
        }
        // 디바이스 코드 폴링
        if (pendingBeforeOk > 0) { pendingBeforeOk--; send(ex, 400, "{\"error\":\"authorization_pending\"}"); return; }
        if (slowDown) { slowDown = false; send(ex, 400, "{\"error\":\"slow_down\"}"); return; }
        send(ex, 200, grant());
    }

    private static String grant() {
        lastIssuedRefresh = "rt-" + issued.incrementAndGet();
        return "{\"access_token\":\"ms-at\",\"refresh_token\":\"" + lastIssuedRefresh + "\",\"expires_in\":3600}";
    }

    private static void login(ServerAccount acct, String cid) throws Exception {
        MsLogin.Device d = MsLogin.begin(cid);
        acct.completeLogin(MsLogin.awaitToken(cid, d));
    }

    // ── 확인 도구 ──
    private interface Thrower { void run() throws Exception; }

    private static void expectFail(Thrower t, String contains, String what) {
        try {
            t.run();
        } catch (Exception ex) {
            check(ex.getMessage() != null && ex.getMessage().contains(contains), what + " — 실제: " + ex.getMessage());
            return;
        }
        throw new AssertionError(what + " — 실패해야 하는데 성공했다");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("FAIL: " + what);
        System.out.println("ok: " + what);
    }

    private static void send(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }
}
