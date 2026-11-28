package kfc.udp.client.streamer;

import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.util.P2PConfig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 디스코드 계정 연동 — mc-signaling 의 {@code /api/v1/discord/link/*}를 부르는 얇은 래퍼(ChzzkLink 와 같은 모양).
 * 연동은 "게임에서 코드를 받고(link/code) → 공식 디스코드의 인증 채널에서 인증하기 버튼을 눌러 그 코드를 친다" 순서다 —
 * 코드 확인·디스코드 쪽 신원·역할(공식 인증)·차단은 전부 서버와 디스코드 봇이 처리하고, 여기서는 코드 발급과 상태 조회만 한다.
 * <p>
 * 두 요청 모두 정품 토큰(MojangAuth)으로만 통한다 — 서버가 토큰의 계정으로 연동하므로 남의 UUID 로 코드를 받을 수 없다.
 * 서버는 디스코드 id 를 모드에 절대 주지 않는다(태그만).
 * <p>
 * 마지막으로 받은 상태는 {@link #cached()}에 남겨 둔다 — 방 목록이 "디스코드 인증자만" 방을 누를 때 기다리지 않고 바로 판단하려고.
 * 판단은 안내용일 뿐이고 실제로 막는 건 서버(rvJoin 의 discord-required)다.
 */
public final class DiscordLink {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-discord");
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(5);
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build();
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "instant-p2p-discord");
        t.setDaemon(true);
        return t;
    });

    /** verified = 연동돼 있고 아직 공식 디스코드에 있으며 차단되지 않음(서버가 판단). tag 는 연동됐을 때만 채워진다. */
    public record Status(boolean linked, boolean verified, String tag, boolean official) {}

    /** 발급된 코드와 만료 시각(System.currentTimeMillis 기준). */
    public record Code(String code, long expiresAtMs) {}

    /** 코드 요청 결과 — code 가 null 이면 error 에 번역 키 꼬리(discord_link.err.*)가 들어 있다. */
    public record CodeResult(Code code, String error) {}

    private static volatile Status cached;

    private DiscordLink() {}

    /** 마지막으로 받은 상태, 아직 못 받았거나 마지막 조회가 실패했으면 null(모름). */
    public static Status cached() {
        return cached;
    }

    /** 연동 코드를 받는다. 서버 제한(계정별 10초에 1번, 전체 대기 코드 상한)에 걸리면 그 사유를 돌려준다. */
    public static CompletableFuture<CodeResult> requestCode() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> resp = sendWithToken("/api/v1/discord/link/code", b -> b.POST(HttpRequest.BodyPublishers.noBody()));
                if (resp == null || resp.statusCode() == 401) return new CodeResult(null, "auth");
                int sc = resp.statusCode();
                if (sc == 429) return new CodeResult(null, "rate");
                if (sc != 200) {
                    LOG.warn("[discord] link/code failed: HTTP {}", sc);
                    return new CodeResult(null, "failed");
                }
                JsonObject o = JsonParser.parseString(resp.body()).getAsJsonObject();
                String code = o.has("code") && o.get("code").isJsonPrimitive() ? o.get("code").getAsString() : "";
                // 서버 형식(8자, 헷갈리는 글자 뺀 대문자·숫자)만 화면에 올린다 — 이상한 값이면 실패로 본다.
                if (!code.matches("[A-Z0-9]{4,16}")) return new CodeResult(null, "failed");
                long ttl = o.has("expiresInSec") ? o.get("expiresInSec").getAsLong() : 600;
                return new CodeResult(new Code(code, System.currentTimeMillis() + Math.max(0, ttl) * 1000L), null);
            } catch (Exception e) {
                LOG.warn("[discord] link/code failed: {}", e.toString());
                return new CodeResult(null, "failed");
            }
        }, EXECUTOR);
    }

    /** 지금 연동 상태를 묻는다 — 실패하면 null(모름)을 완료시키고 캐시도 지운다. */
    public static CompletableFuture<Status> fetchStatus() {
        return CompletableFuture.supplyAsync(DiscordLink::statusBlocking, EXECUTOR);
    }

    /** 방 목록을 열 때 미리 한 번 받아 둔다. */
    public static void refreshAsync() {
        fetchStatus();
    }

    // EXECUTOR 스레드에서만 부른다(블로킹 HTTP).
    private static Status statusBlocking() {
        Status s = null;
        try {
            HttpResponse<String> resp = sendWithToken("/api/v1/discord/link/status", HttpRequest.Builder::GET);
            if (resp != null) {
                if (resp.statusCode() == 200) {
                    JsonObject o = JsonParser.parseString(resp.body()).getAsJsonObject();
                    boolean linked = bool(o, "linked");
                    String tag = linked && o.has("discordTag") && o.get("discordTag").isJsonPrimitive()
                            ? kfc.udp.client.room.PublicRoomBrowser.clean(o.get("discordTag").getAsString(), 40) : "";
                    s = new Status(linked, linked && bool(o, "verified"), tag, linked && bool(o, "official"));
                } else {
                    LOG.warn("[discord] link/status failed: HTTP {}", resp.statusCode());
                }
            }
        } catch (Exception e) {
            LOG.warn("[discord] link/status failed: {}", e.toString());
        }
        cached = s;
        return s;
    }

    /**
     * 정품 토큰을 붙여 보낸다. 401 이면(서버 비밀값이 바뀐 오래된 토큰) 버리고 새로 받아 한 번만 다시 보낸다.
     * 토큰을 못 받으면 null(첫 시도) 또는 마지막 401 응답을 돌려준다. EXECUTOR 스레드에서만 부른다(블로킹).
     */
    private static HttpResponse<String> sendWithToken(String path, java.util.function.UnaryOperator<HttpRequest.Builder> method) throws Exception {
        HttpResponse<String> resp = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (MojangAuth.ensureToken() == null) return resp;
            HttpRequest req = method.apply(HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + path)))
                    .timeout(HTTP_TIMEOUT)).build();
            resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 401) return resp;
            MojangAuth.invalidate();
        }
        return resp;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }
}
