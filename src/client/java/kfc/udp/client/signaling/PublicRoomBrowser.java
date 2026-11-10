package kfc.udp.client.signaling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 방 목록 화면(RoomListScreen)이 쓰는 공개 방 목록 관전자.
 * <p>
 * 방 목록은 서버가 한 곳에 모아 둔다(mc-signaling roomindex.go) — 방장은 공지를 로비에 하나 올리고(PublicRoomAnnouncer), 여기서는
 * 소켓을 열지 않고 {@code GET /api/v1/rooms}로 <b>오래된 방부터 70개</b>를 물어 온다. 태그는 내 채널(규칙 적용 뒤)·스트리머 채널·
 * 검색어·방송 필터·버전 숨기기를 질문에 실어 서버가 가려 주고, 기본 채널("normal")뿐이면 태그 없음 = 모든 태그의 방이다.
 * 화면 끝까지 스크롤하면 {@link #loadMore()}로 70개씩 늘린다 — 갱신은 5초마다 같은 질문을 {@code If-None-Match}로 다시 물어 바뀐 게
 * 없으면 서버가 304 한 줄만 준다.
 * <p>
 * 방의 정보는 서버 값이다(닉네임·UUID·현재 인원·연 시각은 서버가 덮어쓴다). 닫힌 방은 서버 색인에서 빠지므로 다음 갱신에 사라진다 —
 * 한 번 실패해도(순단) 마지막 목록을 그대로 두고 다시 시도한다(실패가 이어지면 간격을 늘린다).
 */
public final class PublicRoomBrowser {

    /** 공개 방 하나의 표시 정보. channel/version/차단 필터링은 여기서 하지 않는다 —
     * 클래스 주석 참고, RoomListScreen이 매 tick 다시 걸러서 즉시 반응하게 한다.
     * hostUuid/bannedHashes는 개인 차단(=밴) 기능용(P2PBanManager 클래스 주석 참고). */
    public record RoomEntry(String code, String title, String hostNickname, String channel, boolean channelAnd,
                             int currentPlayers, int maxPlayers, String version, String hostUuid,
                             String bannedHashes, long hostRttMs, long openedAtMs) {
        /** 내 마인크래프트 버전과 같은 방인지 — 다르면 목록에 회색으로 뜨고 들어갈 수 없다. 모드
         * 버전은 여기서 다시 안 본다 — P2PConfig.publicRoomsLobbyId가 모드 버전을 lobby 자체에
         * 섞어서, 모드 버전이 다른 방은 애초에 이 목록에 도착하지도 않는다(중복 검사였다가
         * 걷어냄 — 전송 중 빈 문자열이 되는 버그까지 겹쳐서 "로비는 통과했는데 화면엔 다르다고
         * 뜨는" 모순이 있었다). */
        public boolean sameVersion() {
            return P2PConfig.MC_VERSION.equals(version);
        }

        /** 내 RTT + 방장 RTT(둘 다 시그널링 서버까지), 아직 모르면 -1 — SignalingRtt 클래스 주석 참고. */
        public long estimatedPingMs() {
            long mine = SignalingRtt.currentMs();
            return mine < 0 || hostRttMs < 0 ? -1 : mine + hostRttMs;
        }
    }

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-public");

    /** 한 번에 보는 방 수 — 끝까지 스크롤하면 이만큼씩 늘린다(서버 상한 700). */
    public static final int PAGE_SIZE = 70;
    private static final long POLL_MS = 5_000;
    private static final long MAX_POLL_MS = 20_000;
    private static final java.net.http.HttpClient HTTP = java.net.http.HttpClient.newHttpClient();

    /** 갱신 예약용 — 전 인스턴스가 하나를 같이 쓴다(화면을 열 때마다 스레드가 쌓이지 않게). */
    private static final ScheduledExecutorService SCHEDULER =
            new ScheduledThreadPoolExecutor(1, r -> {
                Thread t = new Thread(r, "public-room-browse");
                t.setDaemon(true);
                return t;
            });

    // ── 공방이 서버에서 꺼져 있는지 ──────────────────────────────────────────

    /**
     * 서버가 공개 방 목록을 열어 두고 있는지({@code /api/v1/public-rooms} 의 mode).
     * {@code "on"} 이 아니면 목록이 비는 게 정상이라, 화면이 "방이 없다" 대신 그 이유를 말해야
     * 한다 — 안 그러면 사용자는 고장으로 본다. 초대코드는 이것과 무관하게 항상 된다.
     * <p>
     * 아직 못 물어봤거나 확인에 실패하면 {@code "on"} 으로 둔다 — 멀쩡한 서버를 꺼진 것처럼
     * 안내하는 쪽이 더 나쁘다.
     */
    private static volatile String serverMode = "on";
    private static volatile String serverNotice = "";

    /** 서버가 공방을 열어 두고 있는지. */
    public static boolean publicRoomsEnabled() {
        // roles: 역할이 있는 사람만 방을 열 수 있을 뿐 목록은 열려 있다 — 방이 없어도 "닫혀 있다"가 아니라 "방이 없다"
        return "on".equals(serverMode) || "roles".equals(serverMode);
    }

    /** 서버가 함께 내려준 안내(비어 있을 수 있다). */
    public static String serverNotice() {
        return serverNotice;
    }

    /** 토큰을 확보하는 길에 같이 물어본다 — 이미 별도 스레드다(start 주석). */
    private static void refreshServerMode() {
        try {
            java.net.http.HttpRequest req = java.net.http.HttpRequest
                    .newBuilder(java.net.URI.create(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/public-rooms"))
                    .timeout(java.time.Duration.ofSeconds(5))
                    .GET().build();
            java.net.http.HttpResponse<String> res = java.net.http.HttpClient.newHttpClient()
                    .send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return;
            String mode = VillasMsg.field(res.body(), "mode");
            if (mode == null || mode.isBlank()) return;
            serverMode = mode;
            String n = VillasMsg.field(res.body(), "notice");
            serverNotice = n != null ? n : "";
            if (!"on".equals(mode)) LOG.debug("[public] 서버가 공개 방 목록을 제한 중이다 (mode={})", mode);
        } catch (Exception e) {
            LOG.debug("[public] 공방 상태 확인 실패(무시): {}", e.getMessage());
        }
    }

    private volatile boolean running;
    /** 갱신 세대 — 질문이 바뀌거나 멈추면 올라간다. 이전 세대에서 예약된 갱신은 그냥 사라진다. */
    private volatile int epoch;
    private volatile int limit = PAGE_SIZE;
    private volatile boolean more;
    private volatile boolean loading;
    private volatile String search = "";
    private final AtomicReference<List<RoomEntry>> currentRooms = new AtomicReference<>(List.of());
    /** 마지막으로 받은 답의 ETag와 그때의 질문 — 같은 질문일 때만 If-None-Match 를 보낸다. */
    private String etag;
    private String etagQuery;

    /** 시작 — 백그라운드에서 토큰을 확보하고 첫 목록을 받아 오며 즉시 반환. 이미 돌고 있으면 아무것도 안 한다(창 크기 변경 등으로 init 이 다시 불린다). */
    public synchronized void start() {
        if (this.running) return;
        this.running = true;
        int e = ++this.epoch;
        this.limit = PAGE_SIZE;
        SCHEDULER.execute(() -> {
            // 토큰을 먼저 확보한다 — 공방을 테스터 한정으로 돌릴 때 토큰 없이 물으면 빈 목록이 온다. 실패해도 그냥 묻는다.
            MojangAuth.ensureToken();
            // 중계 계정도 여기서 미리 받는다 — 방에 들어가는 순간(렌더 스레드) 기다리지 않게.
            MojangAuth.turnCredentials();
            refreshServerMode();
            poll(e, 0);
        });
    }

    public synchronized void stop() {
        this.running = false;
        this.epoch++;
        this.more = false;
        this.currentRooms.set(List.of());
    }

    /** 내 채널이 바뀌었을 때 — 질문이 달라졌으니 처음(70개)부터 다시 받는다. */
    public synchronized void restart() {
        stop();
        start();
    }

    /** 지금 보이는 방 목록(오래된 순). 바뀔 때만 새 리스트로 교체되므로 참조가 같으면 내용도 같다. */
    public List<RoomEntry> getCurrentRooms() {
        List<RoomEntry> real = currentRooms.get();
        if (FAKE_ROOMS <= 0) return real;
        // 참조가 같으면 내용도 같다는 약속을 지키려고, 실제 목록·채널이 그대로면 같은 합본을 돌려준다.
        String channel = P2PConfig.getChannel();
        if (real != fakeSource || !channel.equals(fakeChannel)) {
            List<RoomEntry> all = new ArrayList<>(real);
            for (int i = 0; i < FAKE_ROOMS; i++) {
                String title = FAKE_TITLES[i % FAKE_TITLES.length];
                // 다섯 개마다 하나는 다른 버전으로 — 회색 표시·버전 숨기기 확인용.
                all.add(new RoomEntry(String.format("FAKE%06d", i), title, "Dummy" + i, channel, false,
                        1 + i % 8, 8, i % 5 == 4 ? "1.21.1" : P2PConfig.MC_VERSION,
                        "00000000-0000-0000-0000-" + String.format("%012d", i),
                        "", new long[]{15, 90, 200, 450, 800, 1500, -1}[i % 7], i));
            }
            fakeRooms = all;
            fakeSource = real;
            fakeChannel = channel;
        }
        return fakeRooms;
    }

    /** 디버그: 방 목록 레이아웃 확인용 가짜 방 수(-Dkfcudp.debug.fakeRooms=84). 누르면 없는 코드라 접속은 실패한다. */
    private static final int FAKE_ROOMS = Integer.getInteger("kfcudp.debug.fakeRooms", 0);
    /** 폭 제한 끝까지 찬 제목(한글 12자·영문 18자)과 짧은 제목을 섞는다. */
    private static final String[] FAKE_TITLES = {
            "야생 같이해요", "가나다라마바사아자차카타", "Survival SMP", "ABCDEFGHIJKLMNOPQR", "건축", "Room - Dummy"};
    private List<RoomEntry> fakeRooms = List.of();
    private List<RoomEntry> fakeSource;
    private String fakeChannel;

    /** 서버에 더 보여 줄 방이 남았는지. */
    public boolean hasMore() {
        return this.more;
    }

    /** 70개를 더 받아 온다 — 이미 받는 중이거나 더 없으면 아무것도 안 한다. 화면 끝까지 스크롤했을 때 부른다. */
    public void loadMore() {
        if (!this.running || !this.more || this.loading || this.limit >= 700) return;
        this.limit += PAGE_SIZE;
        kick(0);
    }

    /** 검색어를 서버에 알린다 — 달라졌을 때만 처음(70개)부터 다시 묻는다(타자 치는 동안 몰리지 않게 0.4초 기다린다). */
    public void setSearch(String text) {
        String q = text == null ? "" : text.trim().toLowerCase(java.util.Locale.ROOT);
        if (q.length() > 40) q = q.substring(0, 40);
        if (q.equals(this.search)) return;
        this.search = q;
        this.limit = PAGE_SIZE;
        kick(400);
    }

    /** 방송 필터·버전 숨기기처럼 질문이 바뀌는 설정이 바뀌었을 때 — 곧바로 다시 묻는다. */
    public void refreshNow() {
        this.limit = PAGE_SIZE;
        kick(0);
    }

    private void kick(long delayMs) {
        if (!this.running) return;
        int e = ++this.epoch;
        SCHEDULER.schedule(() -> poll(e, 0), delayMs, TimeUnit.MILLISECONDS);
    }

    private String queryString() {
        StringBuilder q = new StringBuilder("/api/v1/rooms?v=").append(P2PConfig.modVersionTag())
                .append("&limit=").append(this.limit);
        if (!P2PConfig.seesAllRooms()) {
            for (String t : P2PConfig.effectiveChannels(P2PConfig.getChannels(), P2PConfig.isChannelAnd())) {
                q.append("&t=").append(URLEncoder.encode(t, StandardCharsets.UTF_8));
            }
            for (String s : P2PConfig.getStreamerChannels()) {
                q.append("&s=").append(URLEncoder.encode(s, StandardCharsets.UTF_8));
            }
        }
        if (!this.search.isEmpty()) q.append("&q=").append(URLEncoder.encode(this.search, StandardCharsets.UTF_8));
        switch (P2PConfig.getBroadcastFilter()) {
            case ALLOWED_ONLY -> q.append("&bc=only");
            case DISALLOWED_ONLY -> q.append("&bc=not");
            default -> { }
        }
        if (P2PConfig.isHideOtherVersions()) q.append("&mc=").append(URLEncoder.encode(P2PConfig.MC_VERSION, StandardCharsets.UTF_8));
        return q.toString();
    }

    /** 한 번 묻고 다음을 예약한다. fails 는 연속 실패 수(간격을 늘리는 데 쓴다). 스케줄러 스레드에서만 돈다. */
    private void poll(int e, int fails) {
        if (!this.running || e != this.epoch) return;
        boolean ok = true;
        this.loading = true;
        try {
            String query = queryString();
            java.net.http.HttpRequest.Builder req = java.net.http.HttpRequest
                    .newBuilder(java.net.URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + query)))
                    .timeout(java.time.Duration.ofSeconds(8)).GET();
            if (this.etag != null && query.equals(this.etagQuery)) req.header("If-None-Match", this.etag);
            java.net.http.HttpResponse<String> res = HTTP.send(req.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (e == this.epoch) { // 그 사이 질문이 바뀌었으면 늦게 온 답은 버린다
                if (res.statusCode() == 200) {
                    applyBody(res.body());
                    this.etag = res.headers().firstValue("ETag").orElse(null);
                    this.etagQuery = query;
                } else if (res.statusCode() != 304) {
                    ok = false;
                }
            }
        } catch (Exception ex) {
            ok = false;
            LOG.debug("[public-room] 목록 갱신 실패(무시하고 다시 시도): {}", ex.toString());
        } finally {
            this.loading = false;
        }
        if (!this.running || e != this.epoch) return;
        int f = ok ? 0 : fails + 1;
        long delay = Math.min(POLL_MS * (1L << Math.min(f, 2)), MAX_POLL_MS);
        SCHEDULER.schedule(() -> poll(e, f), delay, TimeUnit.MILLISECONDS);
    }

    /** 서버 답을 목록으로 — 내용이 그대로면 새 리스트를 내보내지 않는다(RoomListScreen 의 캐시가 참조 비교라서). */
    private void applyBody(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        JsonArray arr = o.has("rooms") && o.get("rooms").isJsonArray() ? o.getAsJsonArray("rooms") : new JsonArray();
        List<RoomEntry> all = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            RoomEntry r = parseRoom(el.getAsJsonObject());
            if (r != null) all.add(r);
        }
        this.more = o.has("more") && o.get("more").getAsBoolean();
        if (!all.equals(currentRooms.get())) currentRooms.set(List.copyOf(all));
    }

    private static RoomEntry parseRoom(JsonObject o) {
        String code = str(o, "code");
        if (code.isEmpty()) return null;
        return new RoomEntry(code,
                clean(str(o, "title"), 100), clean(str(o, "nickname"), 40),
                clean(str(o, "channel"), 200), o.has("channel_and") && o.get("channel_and").getAsBoolean(),
                (int) num(o, "current", 0), (int) num(o, "max", 0), clean(str(o, "version"), 24),
                canonicalUuid(str(o, "host_uuid")), str(o, "banned_hashes"),
                num(o, "host_rtt_ms", -1), num(o, "opened_at_ms", Long.MAX_VALUE));
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    private static long num(JsonObject o, String k, long fallback) {
        try {
            return o.has(k) ? o.get(k).getAsLong() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    /** 바깥(다른 플레이어)에서 온 글자를 화면에 올리기 전에 거른다 — 마인크래프트 서식 코드(§)와 제어 문자를 빼고 길이를 자른다
     * (색·가림(§k) 서식으로 목록을 어지럽히거나, 아주 긴 글자열을 매 프레임 그리게 하지 못하게). */
    static String clean(String s, int max) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(Math.min(s.length(), max));
        for (int i = 0; i < s.length() && b.length() < max; i++) {
            char c = s.charAt(i);
            if (c >= 0x20 && c != 0x7f && c != '\u00a7') b.append(c);
        }
        return b.toString();
    }

    /** 호스트 UUID 를 표준 표기로 — 차단 목록과 문자열로 비교하므로, 하이픈이 없거나 대문자인 값으로 차단을 피하지 못하게. 이상하면 빈 값. */
    static String canonicalUuid(String s) {
        try {
            return s == null || s.isEmpty() ? "" : java.util.UUID.fromString(s.length() == 32
                    ? s.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5") : s).toString();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
