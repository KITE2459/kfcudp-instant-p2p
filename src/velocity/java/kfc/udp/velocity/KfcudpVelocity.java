package kfc.udp.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyReloadEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ConsoleCommandSource;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import kfc.udp.core.hostlog.HostEventLog;
import kfc.udp.core.server.ProxyCounts;
import kfc.udp.core.server.ServerPlatform;
import kfc.udp.core.server.ServerRoomService;
import net.kyori.adventure.text.Component;
import org.slf4j.Logger;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Velocity 플러그인 — 프록시의 포트를 고정 초대 코드의 QUIC 터널로 열어, 포트 포워딩 없이 접속하게 한다. 마인크래프트를 아는 부분은 이 파일뿐이고
 * 방 열기·설정·하트비트는 코어(core.server)가 한다(Fabric 서버 어댑터와 같은 코드).
 * <p>
 * 터널은 <b>프록시 하나</b>가 연다 — 그 뒤의 서버들에는 이 모드를 설치하지 않거나 설정의 {@code enabled} 를 끈다(한 네트워크에서 터널을 여는 곳은 한 곳).
 * 공개 방 목록의 인원수는 프록시에 실제 접속해 있는 사람 수다. 설정은 {@code plugins/instant-p2p/p2p-server.json}, 명령은 콘솔 전용이다
 * ({@code p2p status|open|close|reload|regenerate|login|logout|consent}).
 */
public final class KfcudpVelocity {

    /** 백엔드(Paper·Fabric 서버의 이 플러그인)가 방장 기록을 보내는 채널 — 프록시가 받아 방장 연결로 올린다. */
    private static final MinecraftChannelIdentifier HOSTLOG = MinecraftChannelIdentifier.from("instant-p2p:hostlog");

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataDirectory;
    private volatile ServerRoomService service;
    /** 백엔드가 알려 온 접속자 수 — 같은 백엔드에 다른 프록시로 들어온 사람도 세려고(공개 방 인원). */
    private final ProxyCounts counts = new ProxyCounts();

    @Inject
    public KfcudpVelocity(ProxyServer proxy, Logger logger, @DataDirectory Path dataDirectory) {
        this.proxy = proxy;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onInit(ProxyInitializeEvent e) {
        ServerRoomService svc = new ServerRoomService(new Platform());
        this.service = svc;
        proxy.getChannelRegistrar().register(HOSTLOG);
        CommandMeta meta = proxy.getCommandManager().metaBuilder("p2p").plugin(this).build();
        proxy.getCommandManager().register(meta, new P2pCommand());
        // 시그널링·계정 확인을 기다리므로 프록시 시작을 막지 않게 따로 돌린다 — 못 열어도 프록시는 정상으로 뜬다
        proxy.getScheduler().buildTask(this, () -> {
            try {
                svc.start();
            } catch (Exception ex) {
                logger.warn("[instant-p2p] 터널을 열지 못했다(프록시는 그대로 동작한다): {}", ex.getMessage());
            }
        }).schedule();
    }

    /** {@code /velocity reload} — 플러그인 설정(p2p-server.json)도 다시 읽고 방을 다시 연다(콘솔 {@code p2p reload} 와 같다). */
    @Subscribe
    public void onReload(ProxyReloadEvent e) {
        ServerRoomService svc = service;
        if (svc == null) return;
        proxy.getScheduler().buildTask(this, () -> {
            try {
                svc.stop();
                svc.start();
            } catch (Exception ex) {
                logger.warn("[instant-p2p] 다시 열지 못했다: {}", ex.getMessage());
            }
        }).schedule();
    }

    @Subscribe
    public void onShutdown(ProxyShutdownEvent e) {
        ServerRoomService svc = service;
        service = null;
        if (svc != null) svc.stop();
    }

    /** 로그인 맨 앞에서 IP 밴을 확인한다 — 접속자는 프록시에 127.0.0.1:포트 로 보이고, 코어가 그 포트로 실제 IP 를 찾는다(IP 는 여기로 나오지 않는다). */
    @Subscribe
    public void onPreLogin(PreLoginEvent e) {
        ServerRoomService svc = service;
        if (svc == null || !(e.getConnection().getRemoteAddress() instanceof InetSocketAddress a)) return;
        String why = svc.loginCheck(a.getPort());
        if (why != null) e.setResult(PreLoginEvent.PreLoginComponentResult.denied(Component.text(why)));
    }

    /** 백엔드가 보낸 방장 기록 — 백엔드 서버(ServerConnection)가 보낸 것만 받는다(접속자가 이 채널로 보낸 것은 버린다). 접속자에게는 전달하지 않는다. */
    @Subscribe
    public void onPluginMessage(PluginMessageEvent e) {
        if (!HOSTLOG.equals(e.getIdentifier())) return;
        e.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(e.getSource() instanceof ServerConnection from)) return;
        String json = new String(e.getData(), java.nio.charset.StandardCharsets.UTF_8);
        if (json.length() < 64 && counts.accept(from.getServerInfo().getName(), json, System.currentTimeMillis())) { // 백엔드의 인원 보고
            countChanged();
            return;
        }
        HostEventLog.forward(json);
    }

    @Subscribe
    public void onLogin(PostLoginEvent e) {
        HostEventLog.join(e.getPlayer().getUniqueId().toString(), e.getPlayer().getUsername()); // 접속·퇴장은 프록시가 만든다(백엔드는 건너뛴다)
    }

    /** 플레이어가 백엔드 서버에 실제로 붙었다 — 인원은 이때부터 센다(로그인만 하고 백엔드에 못 붙은 사람은 세지 않는다). */
    @Subscribe
    public void onServerPostConnect(ServerPostConnectEvent e) {
        countChanged();
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent e) {
        HostEventLog.leave(e.getPlayer().getUniqueId().toString(), e.getPlayer().getUsername());
        // 나가는 사람은 목록에서 빠진 다음에 센다
        proxy.getScheduler().buildTask(this, this::countChanged).delay(500, TimeUnit.MILLISECONDS).schedule();
    }

    private void countChanged() {
        ServerRoomService svc = service;
        if (svc != null) svc.playerCountChanged();
    }

    // ── 콘솔 명령 ───────────────────────────────────────────────────────────

    private final class P2pCommand implements SimpleCommand {
        @Override
        public void execute(Invocation inv) {
            CommandSource src = inv.source();
            if (!(src instanceof ConsoleCommandSource)) { // 플레이어는 못 쓴다 — 권한 시스템이 프록시마다 달라서 일단 콘솔만
                src.sendMessage(Component.text("This command is console-only."));
                return;
            }
            kfc.udp.core.server.P2pConsole.run(service, inv.arguments(), new kfc.udp.core.server.P2pConsole.Out() {
                @Override public void reply(List<String> lines) { KfcudpVelocity.reply(src, lines); }
                @Override public void async(java.util.function.Supplier<List<String>> job) { KfcudpVelocity.this.async(src, job); }
            }, l -> l);
        }

        @Override
        public List<String> suggest(Invocation inv) {
            return kfc.udp.core.server.P2pConsole.SUBS;
        }

        @Override
        public boolean hasPermission(Invocation inv) {
            return inv.source() instanceof ConsoleCommandSource;
        }
    }

    /** 네트워크를 기다리는 일은 프록시 스레드를 막지 않게 따로 돌리고, 결과를 같은 콘솔에 보낸다. */
    private void async(CommandSource src, java.util.function.Supplier<List<String>> job) {
        reply(src, List.of("처리 중 — 결과는 곧 이 콘솔에 나온다"));
        proxy.getScheduler().buildTask(this, () -> reply(src, job.get())).schedule();
    }

    private static void reply(CommandSource src, List<String> lines) {
        for (String l : lines) src.sendMessage(Component.text(l));
    }

    // ── 코어가 프록시에 묻는 것 ─────────────────────────────────────────────

    private final class Platform implements ServerPlatform {
        @Override public String name() { return "velocity"; }

        @Override public String modVersion() {
            return proxy.getPluginManager().getPlugin("instant-p2p")
                    .flatMap(c -> c.getDescription().getVersion()).orElse("unknown");
        }

        /** 프록시는 여러 마크 버전을 받는다 — 가장 새로 지원하는 버전을 알린다(설정의 mcVersion 으로 바꿀 수 있다). */
        // 프록시 뒤 서버의 버전·Via 는 여기서 알 수 없다 — 목록에서 막지 않고 바닐라·Via 가 접속 때 판정하게 둔다
        @Override public boolean acceptsNewerClients() { return true; }
        @Override public boolean acceptsOlderClients() { return true; }

        @Override public String mcVersion() {
            return com.velocitypowered.api.network.ProtocolVersion.MAXIMUM_VERSION.getMostRecentSupportedVersion();
        }

        @Override public Path configDir() { return dataDirectory; }

        @Override public String defaultTarget() {
            InetSocketAddress a = proxy.getBoundAddress();
            String host = a.getAddress() == null || a.getAddress().isAnyLocalAddress() ? "127.0.0.1" : a.getHostString();
            return host + ":" + a.getPort();
        }

        /** 터널 접속자의 프록시 쪽 로컬 포트(127.0.0.1:포트 의 포트) — 코어가 IP 밴에 쓴다. */
        @Override public Integer playerLocalPort(String name) {
            return proxy.getPlayer(name).map(p -> p.getRemoteAddress() instanceof InetSocketAddress a ? a.getPort() : null).orElse(null);
        }

        /** 백엔드마다 "프록시가 아는 사람"과 "백엔드가 알려 온 실제 접속자"(다른 프록시로 들어온 사람 포함) 중 큰 쪽을 더한다. */
        @Override public int onlinePlayers() {
            long now = System.currentTimeMillis();
            java.util.Map<String, Integer> known = new java.util.HashMap<>();
            for (var p : proxy.getAllPlayers()) p.getCurrentServer().ifPresent(c -> known.merge(c.getServerInfo().getName(), 1, Integer::sum));
            int total = 0;
            for (var s : proxy.getAllServers()) {
                String name = s.getServerInfo().getName();
                total += counts.count(name, known.getOrDefault(name, 0), now);
            }
            return total;
        }

        @Override public int maxPlayers() { return proxy.getConfiguration().getShowMaxPlayers(); }

        /** 정품(online-mode) 프록시만 서명 채팅이 되고, 오프라인 프록시는 공개 목록 조건을 못 맞춘다. force-key-authentication 은 API 로 못 읽어 기본값(켜짐)을 가정한다. */
        @Override public boolean signedChatEnforced() {
            return proxy.getConfiguration().isOnlineMode();
        }

        @Override public void log(String level, String message) {
            if ("WARN".equals(level)) logger.warn("[instant-p2p] {}", message);
            else logger.info("[instant-p2p] {}", message);
        }
    }
}
