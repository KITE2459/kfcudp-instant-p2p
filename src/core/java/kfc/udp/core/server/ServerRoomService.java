package kfc.udp.core.server;

import kfc.udp.core.Core;
import com.google.gson.JsonObject;
import kfc.udp.core.HostBridge;
import kfc.udp.core.auth.MsLogin;
import kfc.udp.core.hostlog.HostEventLog;
import kfc.udp.core.auth.ServerAccount;
import kfc.udp.core.auth.SessionAuth;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 서버 쪽 방 하나 — 서버(또는 프록시)의 포트를 고정 초대 코드의 QUIC 터널로 열어 둔다. Fabric 서버 모드와 Velocity 플러그인이 같이 쓴다.
 * 클라이언트와 다른 점: 코드는 설정 파일에 저장돼 재시작해도 같고, 하트비트(공개 방 조건)를 방을 연 직후부터 30초마다 이 클래스가 보낸다.
 */
public final class ServerRoomService implements P2pService {

    private final ServerPlatform platform;
    private final Path configFile;
    private volatile ServerConfig cfg;
    private volatile ServerCoreEnv env;
    private volatile ScheduledExecutorService timer;
    private volatile boolean running;

    public ServerRoomService(ServerPlatform platform) {
        this.platform = platform;
        this.configFile = platform.configDir().resolve("p2p-server.json");
    }

    private volatile boolean backend;

    /** 프록시 뒤 백엔드에서 로그인·동의 명령을 쳤을 때 — 계정은 방을 여는 프록시 하나에만 둔다(백엔드는 기록만 프록시로 보낸다). */
    private static final List<String> BACKEND_NOTE = List.of(
            "프록시 뒤 서버라서 여기서는 로그인·약관 동의를 하지 않는다 — 프록시(Velocity)의 콘솔에서 p2p login / p2p consent accept 를 한다(이 서버는 기록만 프록시로 보낸다)");

    /** 프록시 뒤 백엔드로 도는가(터널을 열지 않고 기록만 프록시로 보낸다) — 어댑터가 접속·퇴장 기록을 건너뛰는 데 쓴다(프록시가 만든다). */
    public boolean isBackend() { return backend; }

    private boolean isBackendRole(ServerConfig c) {
        String r = c.role == null ? "auto" : c.role.trim().toLowerCase(java.util.Locale.ROOT);
        return r.equals("backend") || (r.equals("auto") && platform.behindProxy());
    }

    /** 설정을 읽고 방을 연다. 꺼져 있으면(enabled=false) 아무것도 안 한다. 실패하면 예외 — 어댑터가 서버를 멈추지 말고 로그만 남기게 한다. */
    public synchronized void start() throws Exception {
        if (running) return;
        cfg = ServerConfig.load(configFile);
        if (cfg.loadError != null) platform.log("WARN", cfg.loadError);
        if (!cfg.enabled) {
            platform.log("INFO", "instant-p2p 서버 모드가 꺼져 있다(" + configFile + " 의 enabled)");
            return;
        }
        if (isBackendRole(cfg)) { // 프록시 뒤 — 터널·하트비트는 프록시가 한다. 여기서는 방장 기록만 프록시로 보낸다
            backend = true;
            HostEventLog.setSink(platform::sendToProxy);
            HostEventLog.setActive(() -> true);
            HostEventLog.setHeartbeat(false);
            HostEventLog.start();
            timer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "instant-p2p-server-room");
                t.setDaemon(true);
                return t;
            });
            timer.scheduleAtFixedRate(this::reportCountToProxy, 5, 30, TimeUnit.SECONDS); // 프록시는 90초 넘게 소식이 없으면 이 서버의 보고를 버린다
            platform.log("INFO", "프록시 뒤에서 돈다 — 터널은 프록시가 열고, 이 서버는 방장 기록만 프록시로 보낸다");
            return;
        }
        backend = false;
        env = new ServerCoreEnv(cfg, platform);
        if (!kfc.udp.core.JreFix.isFixed()) platform.log("WARN", "이 Java 는 보안 수정(CVE-2026-91403/114938)을 갖추지 않았다 — 시그널링이 터널을 거절할 수 있다. Java 를 최신 보안 패치로 올려라");
        Core.install(env);
        String target = cfg.target != null && !cfg.target.isBlank() ? cfg.target : platform.defaultTarget();
        // 같은 코드로 곧바로 다시 열면(재로드) 서버가 이전 방장 연결을 아직 안 놓아 409 로 거절한다 — 잠깐 쉬었다가 다시 해 본다.
        for (int attempt = 1; ; attempt++) {
            try {
                HostBridge.startHost(cfg.inviteCode, target, cfg.hostKey);
                break;
            } catch (Exception e) {
                if (attempt >= 6 || e.getMessage() == null || !e.getMessage().contains(" 409")) throw e;
                Thread.sleep(1500);
            }
        }
        running = true;
        HostEventLog.setHeartbeat(false); // 하트비트는 아래 tick() 이 보낸다
        HostEventLog.start();             // 블록 요약을 1분마다 내보낸다
        platform.log("INFO", "초대 코드 " + cfg.inviteCode + " 로 " + target + " 을(를) 연다" + (cfg.publicRoom ? " (공개 방)" : " (비공개)"));
        timer = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "instant-p2p-server-room");
            t.setDaemon(true);
            return t;
        });
        timer.scheduleAtFixedRate(this::tick, 0, 30, TimeUnit.SECONDS); // 첫 하트비트는 바로 — 서버는 방을 연 뒤 20초 안에 안 오면 공개 방에서 내린다
    }

    private void tick() {
        try {
            if (!running) return;
            HostBridge.hostLog("{\"k\":\"hb\"}");
            publishIfPublic();
        } catch (RuntimeException e) {
            platform.log("WARN", "방 유지 작업 실패: " + e);
        }
    }

    private void publishIfPublic() {
        ServerConfig c = cfg;
        if (!c.publicRoom) return;
        int max = c.maxPlayers > 0 ? c.maxPlayers : platform.maxPlayers();
        int now = platform.onlinePlayers();
        logCount(now, max);
        HostBridge.publishPublicRoom(c.inviteCode, c.title, hostName(c), "", now, max);
    }

    private volatile int lastLoggedCount = -1;

    /** 목록에 알리는 인원이 바뀔 때만 한 줄 — 서버에 실제 접속한 사람 수(직결·P2P 모두)다. */
    private void logCount(int now, int max) {
        if (now == lastLoggedCount) return;
        lastLoggedCount = now;
        platform.log("INFO", "공개 방 인원 " + now + "/" + max + " (서버에 실제 접속한 사람 수)");
    }

    private static String hostName(ServerConfig c) { return c.offlineName != null && !c.offlineName.isBlank() ? c.offlineName : "server"; }

    /** 접속자가 들어오거나 나갔다 — 공개 방 인원 표시를 바로 갱신한다. */
    public void playerCountChanged() {
        if (backend) {
            reportCountToProxy();
            return;
        }
        ServerConfig c = cfg;
        if (!running || c == null || !c.publicRoom) return;
        int max = c.maxPlayers > 0 ? c.maxPlayers : platform.maxPlayers();
        int now = platform.onlinePlayers();
        logCount(now, max);
        HostBridge.updatePublicRoomPlayerCount(now, max);
    }

    /** 프록시 뒤 백엔드 — 이 서버에 실제 접속한 사람 수(어느 프록시로 들어왔든)를 프록시로 알린다. 프록시는 백엔드마다 합산해 공개 방 인원으로 쓴다. */
    private void reportCountToProxy() {
        try {
            if (backend) platform.sendToProxy(ProxyCounts.message(platform.onlinePlayers()));
        } catch (RuntimeException e) {
            platform.log("WARN", "인원 보고 실패: " + e);
        }
    }

    @Override
    public synchronized List<String> setOpen(boolean on) {
        if (backend) return List.of("프록시 뒤 서버라서 방은 프록시가 연다 — 프록시(Velocity)의 콘솔에서 한다");
        if (!on) {
            stop();
            return List.of("방을 닫았다 — p2p open 으로 다시 연다(서버를 다시 켜면 자동으로 열린다)");
        }
        try {
            start();
            return status();
        } catch (Exception e) {
            return List.of("열지 못했다: " + e.getMessage());
        }
    }

    /** 새 초대 코드로 바꿔 다시 연다 — 옛 코드는 바로 닫힌다. */
    public synchronized String regenerateCode() throws Exception {
        boolean was = running;
        stop();
        ServerConfig c = ServerConfig.load(configFile);
        c.inviteCode = ServerConfig.newCode();
        c.save(configFile);
        if (was) start();
        return c.inviteCode;
    }

    public synchronized void stop() {
        running = false;
        if (backend) { // 기록을 보내는 길을 원래대로(다음 start 가 다시 정한다)
            backend = false;
            HostEventLog.setSink(HostBridge::hostLog);
            HostEventLog.setActive(HostBridge::isHosting);
            HostEventLog.setHeartbeat(true);
        }
        ScheduledExecutorService t = timer;
        timer = null;
        if (t != null) t.shutdownNow();
        HostBridge.stopHost();
    }

    /** 명령어·콘솔 상태 출력용 한 줄들. */
    public synchronized java.util.List<String> status() {
        if (backend) {
            return java.util.List.of("상태: 프록시 뒤 — 터널·하트비트·로그인·방장 기록 전송은 프록시가 한다(이 서버는 기록만 프록시로 보낸다)", "접속 중: " + platform.onlinePlayers());
        }
        ServerConfig c = cfg != null ? cfg : ServerConfig.load(configFile);
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("상태: " + (running ? "열림" : "닫힘") + (c.enabled ? "" : " (설정에서 꺼짐)"));
        out.add("초대 코드: " + c.inviteCode);
        out.add("이어 주는 곳: " + (c.target != null && !c.target.isBlank() ? c.target : platform.defaultTarget()));
        out.add("공개 방: " + (c.publicRoom ? "예 — " + c.title : "아니오"));
        out.add("방송 허용: " + (c.allowBroadcast ? "예" : "아니오") + " · 디스코드 인증자만: " + (c.discordOnly ? "예" : "아니오")
                + (c.streamerChannel == null || c.streamerChannel.isBlank() ? "" : " · 스트리머: " + c.streamerChannel));
        out.add("계정: " + accountLine(c));
        out.add("접속 중: " + platform.onlinePlayers());
        return out;
    }

    // ── 운영자 정품 계정과 약관 동의 ────────────────────────────────────────

    /** 서버 운영자의 약관 동의 판 — 클라이언트와 같은 값. */
    public static final int CONSENT_REV = kfc.udp.core.consent.ConsentStore.REV;

    private volatile Thread loginThread;

    private ServerAccount account() {
        ServerCoreEnv e = env;
        return e != null ? e.account() : new ServerAccount(platform.configDir(), ServerConfig.load(configFile).serverId, () -> ServerConfig.load(configFile).msClientId);
    }

    private String accountLine(ServerConfig c) {
        ServerAccount a = account();
        if (a.loggedIn()) return a.name() + " (정품 로그인)";
        return c.offlineName != null && !c.offlineName.isBlank() ? c.offlineName + " (오프라인 시험 이름)" : "없음 — p2p login";
    }

    /** 로그인 안내 줄들을 돌려주고, 사용자가 로그인을 마칠 때까지 뒤에서 기다린다(끝나면 로그로 알리고 방을 다시 연다). */
    public List<String> loginStart() {
        if (backend) return BACKEND_NOTE;
        ServerConfig c = ServerConfig.load(configFile);
        if (c.msClientId == null || c.msClientId.isBlank())
            return List.of("로그인할 수 없다: " + configFile.getFileName() + " 의 msClientId(Azure 앱 client ID)가 비어 있다");
        try {
            MsLogin.Device d = MsLogin.begin(c.msClientId);
            Thread t = new Thread(() -> loginWait(c.msClientId, d), "instant-p2p-login");
            t.setDaemon(true);
            Thread old = loginThread;
            loginThread = t;
            if (old != null) old.interrupt();
            t.start();
            return List.of("다른 기기의 브라우저에서 " + d.verificationUri() + " 을(를) 열고 코드 " + d.userCode() + " 를 입력해 운영자 계정으로 로그인하라",
                    "(" + (d.expiresInSec() / 60) + "분 안에 — 끝나면 이 콘솔에 알려 준다)");
        } catch (Exception e) {
            return List.of("로그인을 시작하지 못했다: " + e.getMessage());
        }
    }

    /** 진행 중인 로그인이 끝날 때까지 기다린다(시험 하니스용). */
    void awaitLogin() throws InterruptedException {
        Thread t = loginThread;
        if (t != null) t.join();
    }

    private void loginWait(String clientId, MsLogin.Device d) {
        try {
            JsonObject tok = MsLogin.awaitToken(clientId, d);
            ServerAccount a = account();
            a.completeLogin(tok);
            platform.log("INFO", "정품 로그인 완료: " + a.name() + " — 방을 다시 연다");
            if (env != null) env.sessionAuth().invalidate();
            synchronized (this) { stop(); start(); }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            platform.log("WARN", "정품 로그인 실패: " + e.getMessage());
        }
    }

    public synchronized List<String> logout() {
        if (backend) return BACKEND_NOTE;
        boolean was = running;
        account().logout();
        stop();
        try {
            if (was) start();
        } catch (Exception e) {
            return List.of("로그아웃했다(계정 파일 삭제) — 방을 다시 열지 못했다: " + e.getMessage());
        }
        return List.of("로그아웃했다(계정 파일 삭제)");
    }

    /** 약관 안내 — 동의는 {@link #consentAccept()}. */
    public List<String> consentInfo() {
        if (backend) return BACKEND_NOTE;
        ServerAccount a = account();
        return List.of("운영자 계정(" + (a.loggedIn() ? a.name() : "로그인 필요") + ")이 약관(판 " + CONSENT_REV + ")에 동의해야 방을 열 수 있다",
                "약관 전문: 공식 디스코드 https://discord.gg/q4D3BjGSKy 또는 모드 jar 의 assets/instant-p2p/terms/*.txt",
                "동의하려면: p2p consent accept (시간·판·운영자 계정이 시그널링 서버에 기록된다)");
    }

    /** 시그널링 서버에 방장 동의를 기록한다. 로그인한 계정이 있어야 한다. */
    public List<String> consentAccept() {
        if (backend) return BACKEND_NOTE;
        ServerAccount a = account();
        kfc.udp.core.auth.McSession dev = ServerCoreEnv.devSession; // 개발 하니스만 채운다
        if (!a.loggedIn() && dev == null) return List.of("먼저 p2p login 으로 운영자 계정에 로그인하라");
        ServerConfig c = ServerConfig.load(configFile);
        try {
            SessionAuth auth = env != null ? env.sessionAuth() : new SessionAuth(c::signalingHttp, () -> null, dev != null ? dev : a);
            if (auth.ensureToken() == null) return List.of("계정 확인(토큰)을 못 받았다: " + auth.lastError());
            java.net.http.HttpResponse<String> res = java.net.http.HttpClient.newHttpClient().send(
                    java.net.http.HttpRequest.newBuilder(java.net.URI.create(auth.withToken(c.signalingHttp() + "/api/v1/consent")))
                            .timeout(java.time.Duration.ofSeconds(10)).header("Content-Type", "application/json")
                            .POST(java.net.http.HttpRequest.BodyPublishers.ofString("{\"rev\":" + CONSENT_REV + ",\"role\":\"host\"}")).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            return List.of(res.statusCode() / 100 == 2 ? "동의를 기록했다 — p2p reload 로 방을 다시 연다" : "동의를 기록하지 못했다(HTTP " + res.statusCode() + ")");
        } catch (Exception e) {
            return List.of("동의를 기록하지 못했다: " + e.getMessage());
        }
    }

    // ── IP 밴(클라이언트 모드와 같은 수준: 메모리에서만 IP 를 쓰고, 디스크엔 HMAC, 화면·로그엔 태그) ──

    /** 터널 접속자의 로그인을 막아야 하면 거절 문구, 아니면 null. 어댑터가 로그인 시점에 부른다 — 인자는 마인크래프트 서버가 본 접속자의 로컬 포트. */
    public String loginCheck(int localPort) {
        ServerCoreEnv e = env;
        if (e == null || e.bans == null) return null;
        String ip = e.tunnelIps.get(localPort);
        if (ip == null || !e.bans.isBanned(ip)) return null; // 터널이 아닌 직접 접속이거나 밴이 아니다
        platform.log("INFO", "IP 밴으로 접속을 막았다");
        return "Your IP is banned from this server.";
    }

    public List<String> ipBan(String player) {
        ServerCoreEnv e = env;
        if (e == null || e.bans == null) return List.of("IP 밴을 쓸 수 없다(방이 닫혔거나 키 파일을 못 만들었다)");
        Integer port = platform.playerLocalPort(player);
        String ip = port == null ? null : e.tunnelIps.get(port);
        if (ip == null) return List.of("접속 중인 P2P(터널) 접속자 중에 '" + player + "' 가 없다 — 정확한 이름을 쓴다 (직접 포트 접속·중계 접속자는 IP 를 알 수 없어 UUID 밴으로 다룬다)"
                + (port == null ? " [서버에서 그 이름의 접속을 못 찾았다]" : " [포트 " + port + ", 매핑 " + e.tunnelIps.size() + "건]"));
        try {
            String tag = e.bans.ban(ip, player);
            return List.of("IP 밴 — 태그 " + tag + " (" + player + "). 다음 접속부터 막힌다. 지금 접속 중이면 kick 으로 내보내라");
        } catch (java.io.IOException ex) {
            return List.of("저장하지 못했다: " + ex.getMessage());
        }
    }

    public List<String> ipUnban(String tag) {
        ServerCoreEnv e = env;
        if (e == null || e.bans == null) return List.of("IP 밴을 쓸 수 없다(방이 닫혔거나 키 파일을 못 만들었다)");
        try {
            return List.of(e.bans.unban(tag) ? "태그 " + tag + " 의 IP 밴을 풀었다" : "그 태그의 IP 밴이 없다");
        } catch (java.io.IOException ex) {
            return List.of("저장하지 못했다: " + ex.getMessage());
        }
    }

    public List<String> ipList() {
        ServerCoreEnv e = env;
        if (e == null || e.bans == null) return List.of("IP 밴을 쓸 수 없다(방이 닫혔거나 키 파일을 못 만들었다)");
        List<IpBanList.Entry> all = e.bans.list();
        if (all.isEmpty()) return List.of("IP 밴 없음");
        List<String> out = new java.util.ArrayList<>();
        out.add("IP 밴 " + all.size() + "건(IP 는 보관하지 않는다 — 태그로 관리):");
        for (IpBanList.Entry x : all) out.add(x.tag() + "  " + x.name() + "  " + java.time.Instant.ofEpochMilli(x.at()));
        return out;
    }
}
