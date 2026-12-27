package kfc.udp.core.signaling;
import kfc.udp.core.moderation.BanList;


import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 닉네임으로 모장에서 계정(UUID)을 찾는다 — 같은 방에 있었던 적이 없는 사람도 차단 화면에서 이름으로 찾아 차단할 수 있게.
 * (신고는 같이 플레이한 기록이 있어야 해서 이렇게 찾은 사람에게는 안 된다.)
 * <p>
 * 결과(없음 포함)는 한 번만 물어보고 기억한다 — 글자를 칠 때마다 모장을 두드리지 않게, 호출하는 쪽이 입력이 잠시 멈췄을 때만 부른다.
 */
public final class MojangLookup {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final long SETTLE_MS = 600;
    private static final int MAX_CACHE = 64;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final Map<String, CompletableFuture<Optional<BanList.BannedEntry>>> cache = new ConcurrentHashMap<>();

    private MojangLookup() {}

    /**
     * 이 닉네임의 계정. 아직 입력 중이거나 형식이 아니거나 조회가 끝나지 않았으면(조회는 백그라운드로 시작) null.
     *
     * @param changedAtMs 검색어를 마지막으로 바꾼 시각
     */
    public static BanList.BannedEntry find(String query, long changedAtMs) {
        String q = query == null ? "" : query.trim();
        if (!NAME.matcher(q).matches() || System.currentTimeMillis() - changedAtMs < SETTLE_MS) return null;
        if (cache.size() >= MAX_CACHE) cache.clear();
        CompletableFuture<Optional<BanList.BannedEntry>> f = cache.computeIfAbsent(q.toLowerCase(Locale.ROOT), k -> lookup(q));
        return f.isDone() ? f.getNow(Optional.empty()).orElse(null) : null;
    }

    /** 지금 바로 찾는다(블로킹, 최대 6초) — 서버 콘솔 명령용. */
    public static Optional<BanList.BannedEntry> byName(String name) {
        return NAME.matcher(name).matches() ? lookup(name).join() : Optional.empty();
    }

    private static CompletableFuture<Optional<BanList.BannedEntry>> lookup(String name) {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
                .timeout(Duration.ofSeconds(6)).GET().build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(res -> {
            if (res.statusCode() != 200) return Optional.<BanList.BannedEntry>empty(); // 204·404 = 없는 이름
            JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
            String id = o.get("id").getAsString();
            if (id.length() != 32) return Optional.<BanList.BannedEntry>empty();
            String dashed = id.substring(0, 8) + "-" + id.substring(8, 12) + "-" + id.substring(12, 16) + "-" + id.substring(16, 20) + "-" + id.substring(20);
            return Optional.of(new BanList.BannedEntry(dashed, o.get("name").getAsString()));
        }).exceptionally(e -> Optional.empty());
    }
}
