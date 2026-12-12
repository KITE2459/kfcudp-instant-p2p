package kfc.udp.core.auth;

import kfc.udp.core.AuthProvider;
import kfc.udp.core.signaling.SignalingMsg;
import kfc.udp.core.Core;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 시그널링 서버에 낼 신원(게시 토큰) — 진짜 마인크래프트 서버가 쓰는 joinServer/hasJoined 흐름 그대로다:
 * <ol>
 *   <li>서버에서 난수 challenge 를 받는다.</li>
 *   <li>{@code joinServer(uuid, accessToken, challenge)} 로 <b>모장에</b> 그 challenge 를 등록한다.</li>
 *   <li>서버에 닉네임 + challenge 를 보내면, 서버가 모장의 {@code hasJoined} 로 직접 확인하고 UUID 에 묶인 토큰을 내려준다.</li>
 * </ol>
 * 증명이 모드가 아니라 모장에서 온다는 게 핵심이다. 마인크래프트 세션({@link McSession})만 갈아 끼우면 클라이언트 모드(플레이어의 세션)와
 * 서버 어댑터(운영자 계정으로 한 번 로그인해 보관한 세션)가 같은 코드를 쓴다 — 코어는 어느 쪽인지 모른다.
 * 오프라인(크랙) 계정은 서버의 예외 목록({@code offline-hosts.json})에 닉네임이 있을 때만 예외다(운영자 혼자 하는 실 테스트용).
 * 원래 클라이언트의 MojangAuth 였던 것을 코어로 옮겼다.
 */
public final class SessionAuth implements AuthProvider {

    private final Supplier<String> httpUrl;
    private final Supplier<String[]> turnOverride;
    private final McSession session;

    /**
     * @param httpUrl      시그널링의 HTTP 주소(https://…)
     * @param turnOverride 시험용 고정 TURN 계정 {user, pass}, 없으면 null 을 돌려주는 함수
     * @param session      이 프로세스가 내세우는 마인크래프트 계정
     */
    public SessionAuth(Supplier<String> httpUrl, Supplier<String[]> turnOverride, McSession session) {
        this.httpUrl = httpUrl;
        this.turnOverride = turnOverride;
        this.session = session;
    }

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-auth");

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    /** 토큰을 미리 이만큼 남겨두고 갱신한다 — 공지 중에 만료되지 않게. */
    private static final long RENEW_BEFORE_MS = 30 * 60 * 1000L;

    private volatile String token;
    private volatile long expiresAtMs;

    /**
     * 확인에 실패한 뒤 다시 묻기까지 — 바로 다시 물으면 서버가 401 을 벌점으로 세어 그 주소를 10분 막고, 방 목록까지 안 열린다
     * (만료된 로그인으로 게임을 켜 둔 사람이 30초에 15번 물어 막혔다). 거절은 다시 로그인해야 풀리므로 길게, 닿지 못한 것은 짧게.
     */
    private static final long RETRY_REJECTED_MS = 5 * 60 * 1000L, RETRY_UNREACHABLE_MS = 30 * 1000L;
    private long retryAtMs;
    /** 실패한 때의 로그인 토큰 — 계정을 다시 로그인하면(값이 바뀌면) 기다리지 않는다. */
    private String failedSession;
    /** 마지막 실패 이유 — 방을 못 올릴 때 사용자에게 보여줄 값. null 이면 문제 없음. */
    private volatile String lastError;
    /** 마지막 실패의 종류 — 방 열기 안내문을 고르는 데 쓴다({@code HostNotices}). relogin/mojang/server/network/blocked, 모르거나 문제 없으면 null. */
    private volatile String failure;

    public String failure() {
        return failure;
    }

    /** joinServer 실패가 로그인 만료인지(relogin), 모장에 닿지 못한 것인지(mojang). 계정 제재 같은 다른 거절은 null. authlib 은 코어에 없어 이름으로 본다. */
    static String joinFailure(Exception e) {
        String type = e.getClass().getSimpleName();
        if (type.equals("InvalidCredentialsException") || type.equals("AuthenticationException")) return "relogin";
        if (type.equals("AuthenticationUnavailableException")) return "mojang";
        if (e instanceof java.io.IOException) {
            String m = String.valueOf(e.getMessage()); // McSession 기본 구현: "joinServer HTTP 403"
            return m.endsWith(" 401") || m.endsWith(" 403") ? "relogin" : "mojang";
        }
        return null;
    }


    /** 지금 쓸 수 있는 토큰, 없으면 null. */
    public String tokenOrNull() {
        String t = token;
        return (t != null && System.currentTimeMillis() < expiresAtMs) ? t : null;
    }

    public String lastError() {
        return lastError;
    }

    /**
     * 서버가 이 토큰을 거절했다(401) — 버려서 다음 {@link #ensureToken}이 새로 받게 한다. 예전엔 서버 비밀값이 바뀌면(서버 재설치·로컬 서버
     * 재시작) 만료 30분 전까지 같은 토큰을 계속 내밀어 "정품 계정 필요"만 되풀이됐다.
     */
    @Override
    public synchronized void invalidate() {
        token = null;
        expiresAtMs = 0;
    }

    // ── TURN 계정 ───────────────────────────────────────────────────────────

    private volatile String[] turn;
    private volatile long turnReuseUntilMs;
    /**
     * 받은 계정을 만료 몇 시간 전까지 쓸지. coturn 은 갱신 요청마다 만료를 다시 보므로, 판 도중에
     * 만료되면 중계가 그 자리에서 끊긴다 — 한 판 길이보다 넉넉히 남아 있을 때만 재사용한다.
     */
    private static final long TURN_REUSE_MARGIN_MS = 6 * 60 * 60 * 1000L;

    /**
     * 중계(TURN) 계정을 시그널링에서 받는다 — jar 에는 계정이 없다(서버 {@code turncreds.go} 주석).
     * <b>네트워크를 기다리므로 블로킹</b>이다. 받아 둔 계정이 충분히 남아 있으면 그대로 쓴다.
     * {@code -Dkfcudp.turn.user/pass} 가 있으면 그걸 쓴다(테스트용).
     *
     * @return {@code {user, pass}}, 못 받으면 null — 그러면 중계 없이(직결만) 간다.
     */
    @Override
    public synchronized String[] turnCredentials() {
        String[] ov = turnOverride.get();
        if (ov != null) return ov;
        String[] c = turn;
        if (c != null && System.currentTimeMillis() < turnReuseUntilMs) return c;
        try {
            // 토큰이 없어도 부른다(인증을 안 쓰는 서버면 그냥 준다). 확인에 실패한 상태면 부르지 않는다 — 401 벌점만 쌓인다.
            if (ensureToken() == null && lastError != null) return null;
            HttpResponse<String> res = get(withToken(httpUrl.get() + "/api/v1/turn/credentials"));
            if (res.statusCode() != 200) {
                LOG.warn("[auth] 중계 계정을 못 받았다(HTTP {}) — 중계 없이 진행한다{}", res.statusCode(),
                        res.statusCode() == 401 ? " (정품 인증 필요)" : "");
                return null;
            }
            String u = SignalingMsg.field(res.body(), "username");
            String p = SignalingMsg.field(res.body(), "password");
            if (u == null || u.isBlank() || p == null || p.isBlank()) return null;
            long exp = 0;
            try {
                exp = Long.parseLong(SignalingMsg.field(res.body(), "expires"));
            } catch (Exception ignored) {}
            // 만료가 없는 계정(서버가 과도기 고정 계정을 줄 때)도 2시간마다 다시 물어본다 —
            // 서버가 임시 계정 방식으로 바뀌면 그걸 따라가야 한다.
            long now = System.currentTimeMillis();
            turnReuseUntilMs = exp > 0 ? exp * 1000L - TURN_REUSE_MARGIN_MS : now + 2 * 60 * 60 * 1000L;
            turn = new String[]{u, p};
            return turn;
        } catch (Exception e) {
            LOG.warn("[auth] 중계 계정 요청 실패 — 중계 없이 진행한다: {}", e.toString());
            return null;
        }
    }

    /** 방 목록·방 열기 화면에서 미리 받아 둔다 — 실제 접속 때 기다리지 않게. */
    public void prefetchTurnAsync() {
        Thread t = new Thread(this::turnCredentials, "instant-p2p-turn-creds");
        t.setDaemon(true);
        t.start();
    }

    /**
     * 시그널링 WS 주소에 게시 토큰을 붙인다 — 토큰이 없으면 주소를 그대로 준다.
     * <p>
     * 서버는 연결 시점에 신원을 봐야 하므로(방은 로비의 peer 존재로 만들어진다) 토큰이 쿼리로
     * 간다. 방을 <b>올리는</b> 쪽과 <b>보는</b> 쪽 둘 다 붙여야 한다 — 공방을 테스터 한정으로
     * 돌릴 때 서버가 "이 사람에게 목록을 보여줄지"를 판단하는 근거가 이것뿐이다.
     */
    @Override
    public String withToken(String url) {
        String t = tokenOrNull();
        if (t == null) return url;
        return url + (url.indexOf('?') < 0 ? '?' : '&') + "token="
                + java.net.URLEncoder.encode(t, java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * 토큰을 확보한다(이미 있고 여유가 있으면 그대로 쓴다). <b>네트워크를 기다리므로 블로킹</b> —
     * 방을 여는 경로에서 부른다.
     *
     * @return 성공하면 토큰, 실패하면 null({@link #lastError}에 이유)
     */
    @Override
    public synchronized String ensureToken() {
        String t = token;
        if (t != null && System.currentTimeMillis() < expiresAtMs - RENEW_BEFORE_MS) return t;
        if (System.currentTimeMillis() < retryAtMs && Objects.equals(failedSession, session.accessToken())) return null;

        failure = null;
        lastError = null;
        String fresh = fetchToken();
        if (fresh != null || lastError == null) { // lastError 없음 = 서버가 인증을 쓰지 않는다
            retryAtMs = 0;
            return fresh;
        }
        boolean unreachable = "network".equals(failure) || "mojang".equals(failure) || "server".equals(failure);
        retryAtMs = System.currentTimeMillis() + (unreachable ? RETRY_UNREACHABLE_MS : RETRY_REJECTED_MS);
        failedSession = session.accessToken();
        if (!unreachable && !"blocked".equals(failure)) {
            Core.env().runOnGameThread(() -> Core.env().toast("instant-p2p.auth.relogin_title", "instant-p2p.auth.relogin_body"));
        }
        return null;
    }

    private String fetchToken() {
        try {
            String challenge = fetchChallenge();
            if (challenge == null) return null;

            if (!registerWithMojang(challenge)) {
                // 오프라인 계정이어도 서버에 한 번 묻는다 — 서버의 정품 인증 예외 목록(offline-hosts.json)에
                // 있으면 토큰이 나온다(offline=1 이면 서버는 모장에 묻지 않는다). 아니면 401 이고, 보여줄 이유는 위의 것 그대로다.
                String why = lastError;
                String kind = failure;
                String offlineToken = verify(challenge, true);
                if (offlineToken == null) {
                    lastError = why;
                    failure = kind;
                }
                return offlineToken;
            }
            return verify(challenge, false);
        } catch (Exception e) {
            lastError = e.getMessage() != null ? e.getMessage() : e.toString();
            if (e instanceof java.io.IOException) failure = "network";
            LOG.warn("[auth] 계정 확인 실패: {}", lastError);
            return null;
        }
    }

    private String fetchChallenge() throws Exception {
        HttpResponse<String> res = get(httpUrl.get() + "/api/v1/auth/challenge");
        if (res.statusCode() == 503) {
            // 서버가 인증을 안 쓰는 상태 — 토큰 없이도 게시가 된다. 조용히 넘어간다.
            lastError = null;
            LOG.debug("[auth] 서버가 인증을 쓰지 않는다 — 토큰 없이 진행");
            return null;
        }
        if (res.statusCode() != 200) {
            lastError = "challenge 발급 실패(" + res.statusCode() + ")";
            failure = "server";
            return null;
        }
        String c = SignalingMsg.field(res.body(), "challenge");
        if (c == null || c.isBlank()) {
            lastError = "challenge 응답 형식 오류";
            failure = "server";
            return null;
        }
        return c;
    }

    /** 이 challenge 로 모장에 joinServer 를 등록한다 — 서버가 hasJoined 로 확인할 수 있게. */
    private boolean registerWithMojang(String challenge) {
        UUID id = session.uuid();
        String accessToken = session.accessToken();
        if (id == null || accessToken == null || accessToken.isBlank()) {
            lastError = "정품 계정으로 로그인되어 있지 않습니다";
            failure = "relogin";
            return false;
        }
        try {
            session.joinServer(id, accessToken, challenge);
            return true;
        } catch (Exception e) {
            // 오프라인 계정·토큰 만료 등. 사용자에게 보여줄 문구는 위에서 정해진다.
            lastError = "모장 서버에 계정 확인을 등록하지 못했습니다";
            failure = joinFailure(e);
            LOG.debug("[auth] joinServer 실패: {}", e.toString());
            return false;
        }
    }

    private String verify(String challenge, boolean offline) throws Exception {
        String name = session.name();
        if (name == null || name.isBlank()) {
            lastError = "닉네임을 알 수 없습니다";
            return null;
        }
        HttpResponse<String> res = get(httpUrl.get() + "/api/v1/auth/verify"
                + "?username=" + enc(name) + "&challenge=" + enc(challenge) + (offline ? "&offline=1" : ""));
        if (res.statusCode() == 403) {
            lastError = "이 계정은 공개 방 등록이 차단되었습니다";
            failure = "blocked";
            return null;
        }
        if (res.statusCode() != 200) {
            lastError = "계정 확인 실패(" + res.statusCode() + ")";
            if (res.statusCode() != 401) failure = "server";
            return null;
        }
        String t = SignalingMsg.field(res.body(), "token");
        if (t == null || t.isBlank()) {
            lastError = "토큰 응답 형식 오류";
            return null;
        }
        long ttl = 0;
        try {
            ttl = Long.parseLong(SignalingMsg.field(res.body(), "expires_in"));
        } catch (Exception ignored) {}
        if (ttl <= 0) ttl = 3600;

        token = t;
        expiresAtMs = System.currentTimeMillis() + ttl * 1000L;
        lastError = null;
        failure = null;
        // UUID·토큰은 로그에 남기지 않는다.
        LOG.info("[auth] 계정 확인 완료 — 공개 방 등록 가능 ({}분)", ttl / 60);
        return t;
    }

    private HttpResponse<String> get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        // 서버의 요청 속도 제한(429) — 인증·중계 계정은 한 번 실패하면 중계 없이/토큰 없이 접속하게 되므로, 잠깐 기다렸다가 두 번까지 다시 묻는다.
        HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        for (int i = 0; i < 2 && res.statusCode() == 429; i++) {
            long sec = res.headers().firstValueAsLong("Retry-After").orElse(2);
            Thread.sleep(Math.min(Math.max(sec, 1), 4) * 1000L + (long) (Math.random() * 400));
            res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        }
        return res;
    }

    /** 지금 로그인한 계정의 UUID(없으면 null) — 동의 기록을 계정별로 구분하는 데 쓴다. */
    public String currentUuidOrNull() {
        try {
            UUID u = session.uuid();
            return u == null ? null : u.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

}
