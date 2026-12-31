package kfc.udp.core.room;

import kfc.udp.core.signaling.MojangAuth;
import kfc.udp.core.signaling.SignalingRtt;
import kfc.udp.core.signaling.SignalingMsg;
import kfc.udp.core.config.P2PConfig;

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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 방 목록 화면(RoomListScreen)이 쓰는 공개 방 목록 관전자.
 * <p>
 * 방 목록은 서버가 한 곳에 모아 둔다(mc-signaling roomindex.go) — 방장은 공지를 로비에 하나 올리고(PublicRoomAnnouncer), 여기서는
 * 소켓을 열지 않고 {@code GET /api/v1/rooms}로 <b>오래된 방부터 처음 30개</b>를 물어 온다. 태그는 내 채널(규칙 적용 뒤)·스트리머 채널·
 * 검색어·방송 필터·버전 숨기기를 질문에 실어 서버가 가려 주고, 기본 채널("normal")뿐이면 태그 없음 = 모든 태그의 방이다.
 * 화면 끝까지 스크롤하면 {@link #loadMore()}로 70개씩 늘린다 — 갱신은 5초마다 같은 질문을 {@code If-None-Match}로 다시 물어 바뀐 게
 * 없으면 서버가 304 한 줄만 준다.
 * <p>
 * 받은 답은 {@link Snapshot} 한 벌로 내보낸다. 질문이 바뀌거나(검색어·필터·채널) 처음부터 다시 받을 때(새로고침·화면 복귀)는
 * 기준 번호({@link #baseline()})가 오른다 — 그 첫 답에 없는 방은 닫힌 게 아니라 범위 밖일 수 있어서, 화면은 그 답으로 목록을 통째로
 * 갈아 끼우고 "삭제됨"은 같은 기준 안에서 빠진 방에만 붙인다. ETag 는 그 답과 한 몸(같은 Snapshot)이라, 목록과 어긋난 ETag 로
 * 304 를 받아 빈 목록에 갇히는 일이 없다(예전엔 멈출 때 목록만 비우고 ETag 는 남겨서, 다른 화면에 다녀오면 그렇게 됐다).
 * <p>
 * 방의 정보는 서버 값이다(닉네임·UUID·현재 인원·연 시각은 서버가 덮어쓴다). 닫힌 방은 서버 색인에서 빠지므로 다음 갱신에 사라진다 —
 * 한 번 실패해도(순단) 마지막 목록을 그대로 두고 다시 시도한다(실패가 이어지면 간격을 늘린다).
 */
public final class PublicRoomBrowser {

    /** 다른 버전 서버에 들어갈 수 있는 클라이언트인지 — ViaFabricPlus 가 깔려 있으면 시작할 때 켠다. */
    public static volatile boolean translates;

    /** 방 공지에 싣는 버전 — 이름·프로토콜·방장 Via 방향. */
    public static String versionSpec(String mc, int protocol, boolean newer, boolean older) {
        return mc + (protocol > 0 ? "/" + protocol : "") + (newer ? "+" : "") + (older ? "-" : "");
    }

    /** 공지 버전에서 프로토콜 번호(없으면 0). */
    public static int protocolOf(String spec) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/(\\d{1,10})").matcher(spec);
        return m.find() ? (int) Math.min(Long.parseLong(m.group(1)), Integer.MAX_VALUE) : 0;
    }

    /** 공개 방 하나의 표시 정보. channel/version/차단 필터링은 여기서 하지 않는다 —
     * 클래스 주석 참고, RoomListScreen이 매 tick 다시 걸러서 즉시 반응하게 한다.
     * hostUuid/bannedHashes는 개인 차단(=밴) 기능용(P2PBanManager 클래스 주석 참고). */
    public record RoomEntry(String code, String title, String hostNickname, String channel,
                             int currentPlayers, int maxPlayers, String version, String hostUuid,
                             String bannedHashes, long hostRttMs, long openedAtMs, boolean official, boolean discordOnly) {
        // official·discordOnly 는 서버가 계산해 붙인다(official = 방장이 warden 에서 고른 디스코드 역할로 인증됨 — 방 목록의 Maker 표시, discordOnly = 그 방의 랑데부 acl) — 공지 내용이 아니다.
        /*
         * 호환은 바닐라와 ViaVersion 계열만 따른다. version = "이름/프로토콜[+][-]" —
         * 바닐라: 프로토콜 번호가 같으면 그대로 들어간다(1.21.7 과 1.21.8 처럼). + = 방장 ViaVersion(더 새 접속자를 받음),
         * - = 방장 ViaBackwards(더 낮은 접속자를 받음). 내 쪽 ViaFabricPlus({@link #translates})는 양방향이다.
         */
        private String spec() {
            int end = version.length();
            while (end > 0 && (version.charAt(end - 1) == '+' || version.charAt(end - 1) == '-')) end--;
            return version.substring(0, end);
        }

        /** 방장의 마인크래프트 버전 이름. */
        public String baseVersion() {
            String s = spec();
            int slash = s.indexOf('/');
            return slash < 0 ? s : s.substring(0, slash);
        }

        public int protocol() {
            return protocolOf(version);
        }

        public boolean acceptsNewer() {
            return version.substring(spec().length()).indexOf('+') >= 0;
        }

        public boolean acceptsOlder() {
            return version.substring(spec().length()).indexOf('-') >= 0;
        }

        public boolean sameVersion() {
            int p = protocol();
            return p > 0 && P2PConfig.MC_PROTOCOL > 0 ? p == P2PConfig.MC_PROTOCOL : P2PConfig.MC_VERSION.equals(baseVersion());
        }

        /** 방 버전과 내 버전의 앞뒤: 음수면 방이 더 낮다. */
        private int order() {
            int p = protocol();
            return p > 0 && P2PConfig.MC_PROTOCOL > 0 ? Integer.compare(p, P2PConfig.MC_PROTOCOL)
                    : kfc.udp.core.signaling.ModVersionCheck.compare(baseVersion(), P2PConfig.MC_VERSION);
        }

        /** 방장 쪽 Via 덕에 들어가는 다른 버전 방 — 목록은 이 방의 버전을 적지 않고(같은 버전처럼 보인다) 마우스를 올릴 때만 알려 준다. */
        public boolean viaHosted() {
            if (sameVersion() || baseVersion().isBlank()) return false;
            int o = order();
            return o < 0 && acceptsNewer() || o > 0 && acceptsOlder();
        }

        /** 내 쪽 변환기(ViaFabricPlus)의 대상 버전. 그대로 들어갈 수 있는 방이면 내 버전 — 방장이 알린 버전으로 낮추면 새 블록이 옛 블록으로 보인다. */
        public String targetVersion() {
            return sameVersion() || viaHosted() ? versionSpec(P2PConfig.MC_VERSION, P2PConfig.MC_PROTOCOL, false, false) : version;
        }

        /** 목록에서 누를 수 있는 방인지. 아니면 회색으로 뜨고 들어갈 수 없다. */
        public boolean joinable() {
            return sameVersion() || viaHosted() || translates && !baseVersion().isBlank();
        }

        /** 내 RTT + 방장 RTT(둘 다 시그널링 서버까지), 아직 모르면 -1 — SignalingRtt 클래스 주석 참고. */
        public long estimatedPingMs() {
            long mine = SignalingRtt.currentMs();
            return mine < 0 || hostRttMs < 0 ? -1 : mine + hostRttMs;
        }
    }

    /**
     * 서버 답 한 벌 — 바뀔 때만 새 객체라 참조가 같으면 내용도 같다(RoomListScreen 의 캐시가 참조 비교라서).
     *
     * @param rooms    오래된 순(서버가 정한 연 시각, 같으면 코드)
     * @param baseline 이 답을 받은 질문의 기준 번호 — {@link #baseline()}와 다르면 옛 질문의 답이다
     * @param limit    물은 방 수 — 같은 기준에서 커졌으면 끝까지 스크롤해 범위가 늘어난 답이다
     * @param more     서버에 더 보여 줄 방이 남았는지
     * @param query    이 답을 받은 질문(토큰 제외) — 입장 직전 확인({@link #checkListed})이 같은 질문을 다시 묻는다
     * @param etag     이 답의 ETag(없으면 null) — rooms 와 한 몸이라 같은 질문을 다시 물을 때만 쓴다
     */
    public record Snapshot(List<RoomEntry> rooms, int baseline, int limit, boolean more, String query, String etag) {}

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-public");

    /** 한 번에 보는 방 수 — 끝까지 스크롤하면 이만큼씩 늘린다(서버 상한 700). */
    public static final int PAGE_SIZE = 70;
    /** 처음 물어 오는 방 수 — 첫 응답을 가볍게 하려고 PAGE_SIZE보다 작게 둔다(1080p 기본 배율 화면 두 장 분량, 2026-11-13). */
    public static final int FIRST_PAGE = 30;
    /** 한 번에 물을 수 있는 방 수 상한 — 서버(roomindex.go roomListMax)와 같다. */
    private static final int MAX_LIMIT = 700;
    private static final long POLL_MS = 5_000;
    private static final long MAX_POLL_MS = 20_000;
    /** 입장 직전 확인을 기다리는 상한 — 넘으면 모른다(null)로 보고 원래대로 접속을 시도한다. */
    private static final long CHECK_TIMEOUT_MS = 3_000;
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

    /** 서버가 공방을 열어 두고 있는지. */
    public static boolean publicRoomsEnabled() {
        // roles: 역할이 있는 사람만 방을 열 수 있을 뿐 목록은 열려 있다 — 방이 없어도 "닫혀 있다"가 아니라 "방이 없다"
        return "on".equals(serverMode) || "roles".equals(serverMode);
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
            String mode = SignalingMsg.field(res.body(), "mode");
            if (mode == null || mode.isBlank()) return;
            serverMode = mode;
            if (!"on".equals(mode)) LOG.debug("[public] 서버가 공개 방 목록을 제한 중이다 (mode={})", mode);
        } catch (Exception e) {
            LOG.debug("[public] 공방 상태 확인 실패(무시): {}", e.getMessage());
        }
    }

    // 질문 상태는 this 를 잡고 바꾼다 — 화면(렌더 스레드)이 바꾸고 갱신 스레드가 그 값으로 질문을 만든다.
    // running·epoch·baseline 은 잡지 않고도 읽게 volatile 이다(쓰기는 늘 this 를 잡고).
    private volatile boolean running;
    /** 갱신 세대 — 질문이 바뀌거나 멈추면 올라간다. 이전 세대에서 예약된 갱신과 늦게 온 답은 그냥 사라진다. */
    private volatile int epoch;
    /** 기준 번호 — 질문이 바뀌거나 처음부터 다시 받을 때 오른다(클래스 주석). */
    private volatile int baseline;
    private int limit = FIRST_PAGE;
    private String search = "";
    /** 다음 한 번은 ETag 없이 통째로 받는다 — [새로 고침]. */
    private boolean fullNext;
    /** 마지막으로 받기에 실패한 질문의 기준 번호(0 = 없음) — 그 기준의 답이 아직 없을 때만 실패로 본다({@link #loadFailed()}). */
    private volatile int failedBaseline;
    private final AtomicReference<Snapshot> current =
            new AtomicReference<>(new Snapshot(List.of(), 0, FIRST_PAGE, false, "", null));

    /** 시작 — 백그라운드에서 토큰을 확보하고 첫 목록을 받아 오며 즉시 반환. 이미 돌고 있으면 아무것도 안 한다(창 크기 변경 등으로 init 이 다시 불린다).
     * 다른 화면(차단 목록 등)에 다녀와 다시 시작할 때도 새 기준으로 받는다 — 비운 사이 닫힌 방을 "삭제됨"으로 늘어놓지 않게. 받던 범위(limit)는 그대로 둔다. */
    public synchronized void start() {
        if (this.running) return;
        this.running = true;
        this.baseline++;
        int e = ++this.epoch;
        SCHEDULER.execute(() -> {
            // 토큰을 먼저 확보한다 — 공방을 테스터 한정으로 돌릴 때 토큰 없이 물으면 빈 목록이 온다. 실패해도 그냥 묻는다.
            MojangAuth.ensureToken();
            // 중계 계정도 여기서 미리 받는다 — 방에 들어가는 순간(렌더 스레드) 기다리지 않게.
            MojangAuth.turnCredentials();
            refreshServerMode();
            poll(e, 0);
        });
    }

    /** 멈춤 — 가진 답(과 그 ETag)은 그대로 둔다. 다시 시작하면 그 ETag 로 물어 바뀐 게 없으면 304 로 같은 목록을 새 기준으로 쓴다. */
    public synchronized void stop() {
        this.running = false;
        this.epoch++;
    }

    /** 내 채널이 바뀌었을 때 — 질문이 달라졌으니 처음(30개)부터 다시 받는다. */
    public synchronized void restart() {
        stop();
        this.limit = FIRST_PAGE;
        start();
    }

    /** 지금 가진 답(오래된 순). 바뀔 때만 새 객체로 교체되므로 참조가 같으면 내용도 같다. */
    public Snapshot snapshot() {
        Snapshot real = this.current.get();
        if (FAKE_ROOMS <= 0) return real;
        // 참조가 같으면 내용도 같다는 약속을 지키려고, 실제 답·채널이 그대로면 같은 합본을 돌려준다.
        String channel = P2PConfig.getWatchKey();
        int b = this.baseline;
        if (real != fakeSource || !channel.equals(fakeChannel) || b != fakeBaseline) {
            List<RoomEntry> all = new ArrayList<>(real.rooms());
            for (int i = 0; i < FAKE_ROOMS; i++) {
                String title = FAKE_TITLES[i % FAKE_TITLES.length];
                // 셋에 하나는 방송 허용, 그중 둘에 하나는 허용 스트리머까지 단다 — 방 목록의 방송 표시·툴팁 확인용
                // (공지 문자열 형식은 P2PConfig.announcedChannel 참고).
                String fakeChannel = fakeChannelOf(i) + (i % 3 == 0 ? ",broadcast" : "");
                // 다섯 개마다 하나는 다른 버전으로 — 회색 표시·버전 숨기기 확인용(그 앞 칸은 방장이 ViaVersion 을 쓰는 낮은 버전 방).
                all.add(new RoomEntry(String.format("FAKE%06d", i), title, "Dummy" + i, fakeChannel,
                        1 + i % 8, 8, i % 5 == 4 ? "1.21.1" : i % 5 == 3 ? "1.21.1+" : P2PConfig.MC_VERSION,
                        "00000000-0000-0000-0000-" + String.format("%012d", i),
                        "", new long[]{15, 90, 200, 450, 800, 1500, -1}[i % 7], i,
                        i % 4 == 0, i % 4 == 1)); // 넷에 하나는 Maker 방장, 또 하나는 디스코드 인증자만 — 표시 확인용
            }
            // 기준 번호는 지금 질문의 것을 단다 — 실제 답의 기준을 따르면 서버가 꺼져 답이 없을 때 화면이 옛 질문의 답으로 보고
            // 버려서(RoomListScreen.displayRooms) 가짜 방이 하나도 안 뜬다. 서버 없이 방 목록 화면을 확인하려고 쓰는 스위치다.
            fakeSnapshot = new Snapshot(List.copyOf(all), b, real.limit(), real.more(), real.query(), real.etag());
            fakeSource = real;
            fakeChannel = channel;
            fakeBaseline = b;
        }
        return fakeSnapshot;
    }

    /** 가짜 방의 태그·채널 — 내 필터에 맞춰 섞는다(채널만·채널+태그·태그·미지정·안 걸리는 방). 필터가 비었으면 시험용 이름을 쓴다. */
    private static String fakeChannelOf(int i) {
        List<String> s = P2PConfig.getWatchStreamerChannels(), t = P2PConfig.getWatchChannels();
        String streamer = s.isEmpty() ? "테스트방송" + (i / 6 % 3 + 1) : s.get(i / 6 % s.size());
        String tag = t.isEmpty() ? "야생" : t.get(i / 6 % t.size());
        return switch (i % 6) {
            case 0 -> "streamer=" + streamer;
            case 1 -> tag + ",streamer=" + streamer;
            case 2, 3 -> tag;
            case 4 -> "";
            default -> "안걸리는태그,streamer=FakeStreamer";
        };
    }

    /** 지금 질문의 기준 번호 — 화면은 이 번호의 답만 목록에 반영한다(클래스 주석). */
    public int baseline() {
        return this.baseline;
    }

    /** 지금 질문의 답을 아직 못 받았는지 — 처음 열 때, 새로 고침·검색어·필터·채널을 바꾼 직후. */
    public boolean awaitingAnswer() {
        return this.current.get().baseline() != this.baseline;
    }

    /** 지금 질문의 답을 아직 못 받았고 마지막 시도가 실패했는지 — 다시 시도는 간격을 늘려 가며 계속한다(poll). */
    public boolean loadFailed() {
        int b = this.baseline;
        return this.failedBaseline == b && this.current.get().baseline() != b;
    }

    /** 디버그: 방 목록 레이아웃 확인용 가짜 방 수(-Dkfcudp.debug.fakeRooms=84). 누르면 입장 직전 확인에서 "삭제됨"이 된다(서버 목록에 없는 코드). */
    private static final int FAKE_ROOMS = Integer.getInteger("kfcudp.debug.fakeRooms", 0);
    /** 짧은 제목, 방 칸에 딱 차는 제목(한글 12자·영문 18자), 칸을 넘는 긴 제목(글자 수 상한 32자까지 — 칸에서 끝이 …로 줄어든다)을 섞는다. */
    private static final String[] FAKE_TITLES = {
            "야생 같이해요", "가나다라마바사아자차카타", "Survival SMP", "ABCDEFGHIJKLMNOPQR", "건축", "Room - Dummy",
            "주말마다 함께하는 느긋한 야생 서버, 초보자도 환영해요", "[공방] 하드코어 같이 하실 분 구합니다 8명까지",
            "Chill survival SMP, newbies OK!!", "WWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWW"};
    private Snapshot fakeSnapshot;
    private Snapshot fakeSource;
    private String fakeChannel;
    private int fakeBaseline;

    /** 서버에 더 보여 줄 방이 남았는지 — 새 질문의 답을 기다리는 중이면 옛 답의 값이라 false. */
    public boolean hasMore() {
        Snapshot s = this.current.get();
        return s.more() && s.baseline() == this.baseline;
    }

    /** 70개를 더 받아 온다 — 직전에 늘린 범위의 답이 아직 안 왔거나(매 tick 불려도 한 번만 늘린다) 더 없으면 아무것도 안 한다. 화면 끝까지 스크롤했을 때 부른다. */
    public synchronized void loadMore() {
        Snapshot s = this.current.get();
        if (!this.running || !s.more() || s.baseline() != this.baseline || s.limit() != this.limit || this.limit >= MAX_LIMIT) return;
        this.limit = Math.min(MAX_LIMIT, this.limit + PAGE_SIZE);
        kick(0);
    }

    /** 검색어를 서버에 알린다 — 달라졌을 때만 처음(30개)부터 새 기준으로 다시 묻는다(타자 치는 동안 몰리지 않게 0.4초 기다린다). */
    public synchronized void setSearch(String text) {
        String q = text == null ? "" : text.trim().toLowerCase(java.util.Locale.ROOT);
        if (q.length() > 40) q = q.substring(0, 40);
        if (q.equals(this.search)) return;
        this.search = q;
        this.limit = FIRST_PAGE;
        this.baseline++;
        kick(400);
    }

    /** 방송 필터·버전 숨기기처럼 질문이 바뀌는 설정이 바뀌었을 때 — 곧바로 처음(30개)부터 새 기준으로 다시 묻는다. */
    public synchronized void refreshNow() {
        this.limit = FIRST_PAGE;
        this.baseline++;
        kick(0);
    }

    /**
     * [새로고침] — 가진 답을 믿지 않고 처음(30개)부터 새 기준으로 다시 받는다. 첫 요청은 ETag 없이 통째로 받고, 그 전에 토큰(만료가
     * 가까우면 새로 받는다)과 서버의 공방 상태도 다시 확인한다 — 오래 켜 둔 화면에서 토큰이 만료돼 목록이 비었을 때도 이걸로 풀린다.
     */
    public synchronized void refresh() {
        if (!this.running) return;
        this.limit = FIRST_PAGE;
        this.baseline++;
        this.fullNext = true;
        int e = ++this.epoch;
        SCHEDULER.execute(() -> {
            MojangAuth.ensureToken();
            refreshServerMode();
            poll(e, 0);
        });
    }

    /** 질문·범위는 그대로 두고 지금 바로 한 번 더 묻는다 — 입장 직전 확인에서 방이 사라진 걸 알았을 때 목록 전체가 곧바로 따라오게. */
    public synchronized void pollNow() {
        kick(0);
    }

    /**
     * 입장 직전 확인 — 이 방이 서버 목록에 아직 있는지 지금 한 번 묻는다. 마지막 답과 같은 질문(같은 범위)을 다시 물으므로, 그 답에
     * 있던 방이 살아 있으면 반드시 다시 들어 있다(목록은 서버가 정한 연 시각 순이라 더 오래된 방이 새로 끼어들지 않는다).
     * 같은 ETag 면(304) 마지막 답 그대로다.
     *
     * @return TRUE 있다, FALSE 없다(닫혔거나 목록에서 내려갔다), null 모른다(네트워크 실패·시간 초과 — 원래대로 접속을 시도하게 둔다).
     *         완료는 HTTP 스레드에서 온다.
     */
    public CompletableFuture<Boolean> checkListed(String code) {
        Snapshot s = this.current.get();
        if (s.query().isEmpty()) return CompletableFuture.completedFuture(null); // 아직 받은 답이 없다
        java.net.http.HttpRequest.Builder req = java.net.http.HttpRequest
                .newBuilder(java.net.URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + s.query())))
                .timeout(java.time.Duration.ofMillis(CHECK_TIMEOUT_MS)).GET();
        if (s.etag() != null) req.header("If-None-Match", s.etag());
        return HTTP.sendAsync(req.build(), java.net.http.HttpResponse.BodyHandlers.ofString())
                .thenApply(res -> {
                    if (res.statusCode() == 304) return listed(s.rooms(), code);
                    if (res.statusCode() == 200) return listed(parse(res.body()).rooms(), code);
                    return (Boolean) null;
                })
                .exceptionally(ex -> {
                    LOG.debug("[public-room] 입장 직전 확인 실패(그대로 접속을 시도): {}", ex.toString());
                    return null;
                });
    }

    private static Boolean listed(List<RoomEntry> rooms, String code) {
        return rooms.stream().anyMatch(r -> r.code().equals(code));
    }

    /** 부르는 쪽이 this 를 잡고 있다. */
    private void kick(long delayMs) {
        if (!this.running) return;
        int e = ++this.epoch;
        SCHEDULER.schedule(() -> poll(e, 0), delayMs, TimeUnit.MILLISECONDS);
    }

    private String queryString() {
        StringBuilder q = new StringBuilder("/api/v1/rooms?v=").append(P2PConfig.modVersionTag())
                .append("&limit=").append(this.limit);
        if (!P2PConfig.seesAllRooms()) {
            for (String t : P2PConfig.getWatchChannels()) {
                q.append("&t=").append(URLEncoder.encode(t, StandardCharsets.UTF_8));
            }
            for (String s : P2PConfig.getWatchStreamerChannels()) {
                q.append("&s=").append(URLEncoder.encode(s, StandardCharsets.UTF_8));
            }
        }
        if (!this.search.isEmpty()) q.append("&q=").append(URLEncoder.encode(this.search, StandardCharsets.UTF_8));
        switch (P2PConfig.getBroadcastFilter()) {
            case ALLOWED_ONLY -> q.append("&bc=only");
            case DISALLOWED_ONLY -> q.append("&bc=not");
            default -> { }
        }
        // 「다른 버전 숨기기」는 화면(RoomListFilter)에서만 거른다 — 서버의 mc= 는 글자가 똑같은 방만 남겨 들어갈 수 있는 낮은 버전 방까지 빠진다.
        return q.toString();
    }

    /** 질문 한 벌 — 세대·기준·범위가 서로 어긋나지 않게 this 를 잡은 채로 한꺼번에 만든다. */
    private record Request(String query, int baseline, int limit, boolean useEtag) {}

    /** 한 번 묻고 다음을 예약한다. fails 는 연속 실패 수(간격을 늘리는 데 쓴다). 스케줄러 스레드에서만 돈다. */
    private void poll(int e, int fails) {
        Request q;
        synchronized (this) {
            if (!this.running || e != this.epoch) return;
            q = new Request(queryString(), this.baseline, this.limit, !this.fullNext);
            this.fullNext = false;
        }
        boolean ok = true;
        try {
            Snapshot cur = this.current.get();
            boolean conditional = q.useEtag() && cur.etag() != null && q.query().equals(cur.query());
            java.net.http.HttpRequest.Builder req = java.net.http.HttpRequest
                    .newBuilder(java.net.URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + q.query())))
                    .timeout(java.time.Duration.ofSeconds(8)).GET();
            if (conditional) req.header("If-None-Match", cur.etag());
            long sentAt = System.nanoTime();
            java.net.http.HttpResponse<String> res = HTTP.send(req.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            // 방 목록이 HTTP 로 바뀐 뒤로는 웹소켓이 없어서 핑 막대의 표본이 접속을 한 번 시도해야 생겼다 — 이 왕복 시간도 표본으로 쓴다(최솟값을 쓰므로 첫 TLS 핸드셰이크가 낀 값은 곧 밀려난다).
            if (res.statusCode() == 200 || res.statusCode() == 304) {
                SignalingRtt.record((System.nanoTime() - sentAt) / 1_000_000);
                // 서버가 알려 주는 최신 모드 버전 — 내 것보다 높으면 서명된 매니페스트를 확인해 알린다(Core.env().onLatestVersionHint). 몇 초마다 가는 이 요청이 알림 통로다.
                res.headers().firstValue("X-Mod-Version").ifPresent(v -> kfc.udp.core.Core.env().onLatestVersionHint(v));
            }
            if (res.statusCode() == 200) {
                Page p = parse(res.body());
                publish(e, q, p.rooms(), p.more(), res.headers().firstValue("ETag").orElse(null));
            } else if (res.statusCode() == 304 && conditional) {
                publish(e, q, cur.rooms(), cur.more(), cur.etag()); // 바뀐 게 없다 — 같은 답을 이번 질문(기준·범위)의 답으로 낸다
            } else {
                ok = false;
            }
        } catch (Exception ex) {
            ok = false;
            LOG.debug("[public-room] 목록 갱신 실패(무시하고 다시 시도): {}", ex.toString());
        }
        if (!ok) this.failedBaseline = q.baseline();
        if (!this.running || e != this.epoch) return;
        int f = ok ? 0 : fails + 1;
        long delay = Math.min(POLL_MS * (1L << Math.min(f, 2)), MAX_POLL_MS);
        SCHEDULER.schedule(() -> poll(e, f), delay, TimeUnit.MILLISECONDS);
    }

    /** 답을 내보낸다 — 그 사이 질문이 바뀌었거나 멈췄으면(세대가 다르면) 늦게 온 답이라 버린다. 내용·질문이 그대로면 객체도 그대로 둔다. */
    private synchronized void publish(int e, Request q, List<RoomEntry> rooms, boolean more, String etag) {
        if (!this.running || e != this.epoch) return;
        Snapshot cur = this.current.get();
        if (cur.baseline() == q.baseline() && cur.limit() == q.limit() && cur.more() == more && cur.query().equals(q.query())
                && java.util.Objects.equals(cur.etag(), etag) && cur.rooms().equals(rooms)) return;
        this.current.set(new Snapshot(List.copyOf(rooms), q.baseline(), q.limit(), more, q.query(), etag));
    }

    private record Page(List<RoomEntry> rooms, boolean more) {}

    private static Page parse(String body) {
        JsonObject o = JsonParser.parseString(body).getAsJsonObject();
        JsonArray arr = o.has("rooms") && o.get("rooms").isJsonArray() ? o.getAsJsonArray("rooms") : new JsonArray();
        List<RoomEntry> all = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            RoomEntry r = parseRoom(el.getAsJsonObject());
            if (r != null) all.add(r);
        }
        return new Page(List.copyOf(all), o.has("more") && o.get("more").getAsBoolean());
    }

    private static RoomEntry parseRoom(JsonObject o) {
        String code = str(o, "code");
        if (code.isEmpty()) return null;
        return new RoomEntry(code,
                clean(str(o, "title"), 100), clean(str(o, "nickname"), 40),
                clean(str(o, "channel"), 200),
                (int) num(o, "current", 0), (int) num(o, "max", 0), clean(str(o, "version"), 24),
                canonicalUuid(str(o, "host_uuid")), str(o, "banned_hashes"),
                num(o, "host_rtt_ms", -1), num(o, "opened_at_ms", Long.MAX_VALUE),
                o.has("official") && o.get("official").getAsBoolean(), o.has("discord_only") && o.get("discord_only").getAsBoolean());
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
    public static String clean(String s, int max) {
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
