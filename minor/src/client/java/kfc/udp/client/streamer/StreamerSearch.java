package kfc.udp.client.streamer;

import kfc.udp.client.moderation.ExpelManager;
import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.util.P2PConfig;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 스트리머 채널 검색 — 방 만들기 마법사(RoomWizardScreen)의 스트리머 단계가 쓴다.
 * <p>
 * 서버의 {@code GET /api/v1/streamers/search?q=}(mc-signaling streamersearch.go)를 부른다. 서버는 치지직 연동 목록(chzzk-links.json,
 * 시작할 때 메모리에 올려 둔 것)에서 방송인 역할 기준(팔로워 1000명 이상, 관리자가 막지 않은 채널)에 맞는 채널만 찾아 준다 — 그래서
 * 모드에 연동하지 않은 채널은 나오지 않고, 화면의 "직접 입력"으로 넣는다.
 * <p>
 * 지금 프로토콜은 채널 <b>이름</b>만 싣는다(P2PConfig.streamerChannels, 방송인 권한도 ExpelManager.streamerEntitled 가 이름으로 비교한다) —
 * id 는 화면에서 동명이인을 구분하는 용도뿐이다.
 * <p>
 * 실패(네트워크·서버 오류, 정품 확인 실패)는 future 를 예외로 끝낸다 — 화면이 "검색 실패"로 보여 주고 직접 입력은 그대로 된다.
 */
public final class StreamerSearch {

    /** 검색 결과 한 줄 — sameNameCount 는 이름이 같은 채널 수(동명이인 표시용, 서버가 센다). */
    public record Hit(String channelId, String channelName, int sameNameCount) { }

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-streamer-search");
    private static final Gson GSON = new Gson();
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(5);
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build();
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "instant-p2p-streamer-search");
        t.setDaemon(true);
        return t;
    });
    /** 서버의 검색어 상한(streamerSearchMaxQuery)과 같다 — 넘으면 서버가 400 으로 거절한다. */
    private static final int MAX_QUERY = 40;

    private StreamerSearch() { }

    /** 이름이나 id 로 찾는다(앞의 @ 는 뗀다). 결과는 비동기로 온다 — 정품 확인 토큰을 확보하느라 기다릴 수 있어 늘 백그라운드에서 돈다. */
    public static CompletableFuture<List<Hit>> search(String query) {
        String raw = query.trim();
        String q = key(raw.startsWith("@") ? raw.substring(1) : raw);
        if (q.isEmpty()) return CompletableFuture.completedFuture(List.of());
        String sent = q.codePointCount(0, q.length()) > MAX_QUERY ? q.substring(0, q.offsetByCodePoints(0, MAX_QUERY)) : q;
        return CompletableFuture.supplyAsync(() -> searchBlocking(sent), EXECUTOR);
    }

    // EXECUTOR 스레드에서만 부른다(블로킹 HTTP).
    private static List<Hit> searchBlocking(String q) {
        MojangAuth.ensureToken(); // 서버는 정품 확인 토큰이 있어야 답한다(목록을 모드 밖에서 긁어 가는 것을 줄이려고)
        HttpRequest req = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(
                        P2PConfig.SIGNALING_HTTP_URL + "/api/v1/streamers/search?q=" + URLEncoder.encode(q, StandardCharsets.UTF_8))))
                .timeout(HTTP_TIMEOUT)
                .GET()
                .build();
        HttpResponse<String> resp;
        try {
            resp = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("streamer search interrupted", e);
        }
        if (resp.statusCode() != 200) {
            LOG.warn("[streamer-search] HTTP {}", resp.statusCode());
            throw new IllegalStateException("streamer search HTTP " + resp.statusCode());
        }
        return parse(resp.body());
    }

    // 서버 응답도 믿지 않는다 — 빈 이름·id 는 버리고, 글자 수는 화면 쪽 정리 규칙(P2PConfig.cleanStreamerChannel)이 다시 다듬는다.
    private static List<Hit> parse(String body) {
        JsonObject o = GSON.fromJson(body, JsonObject.class);
        JsonArray arr = o != null && o.has("results") && o.get("results").isJsonArray() ? o.getAsJsonArray("results") : new JsonArray();
        List<Hit> out = new ArrayList<>();
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) continue;
            JsonObject h = e.getAsJsonObject();
            String id = h.has("channelId") ? h.get("channelId").getAsString() : "";
            String name = h.has("channelName") ? h.get("channelName").getAsString() : "";
            int same = h.has("sameNameCount") ? h.get("sameNameCount").getAsInt() : 1;
            if (!id.isBlank() && !name.isBlank()) out.add(new Hit(id, name, Math.max(1, same)));
        }
        return List.copyOf(out);
    }

    /** 비교 키 — P2PConfig.sameStreamerChannel 과 같은 정규화(NFKC·앞뒤 공백·소문자). */
    private static String key(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
    }
}
