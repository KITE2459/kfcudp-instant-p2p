package kfc.udp.paper;

import kfc.udp.core.server.ServerPlatform;
import kfc.udp.core.server.ServerRoomService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.FileInputStream;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Paper 플러그인 — 서버의 포트를 고정 초대 코드의 QUIC 터널로 열어, 포트 포워딩 없이 접속하게 한다. 동작은 Fabric 서버 어댑터와 같다: 마인크래프트를 아는
 * 부분은 이 모듈뿐이고, 방 열기·설정·하트비트·로그인·동의·IP 밴은 코어(core.server)가 한다. 설정은 {@code plugins/instant-p2p/p2p-server.json},
 * 명령은 콘솔에서만 쓴다({@code /p2p status|reload|regenerate|login|logout|consent|ipban|ipunban|iplist}).
 * <p>
 * 두 가지로 쓴다. <b>단독</b>: 이 서버가 터널을 열고 방장 기록(채팅·명령어·블록·표지판·책 등, {@link HostLogListener})을 시그널링에 올린다. <b>Velocity 연동</b>:
 * 프록시 뒤에 있으면(Paper 설정에서 Velocity 전달 또는 BungeeCord 모드가 켜져 있거나 설정의 role 이 backend) 터널·하트비트·기록 전송은 프록시의 플러그인이
 * 하고, 여기서는 방장 기록만 플러그인 메시지({@value #CHANNEL})로 프록시에 넘긴다 — 한 네트워크에서 방을 여는 곳은 한 곳이다.
 * 접속 인원은 서버에 실제 접속한 사람 수다. Folia 는 지원하지 않는다.
 */
public final class KfcudpPaper extends JavaPlugin implements Listener {

    private volatile ServerRoomService service;
    private final AtomicInteger online = new AtomicInteger();
    /** 로그인 시점에 못 막아(옛 Paper) 입장 뒤에 내보낸 접속자 — 입장·퇴장 메시지를 숨기려고 기억한다. */
    private final Set<UUID> kicked = ConcurrentHashMap.newKeySet();
    /** 프록시 뒤일 때 방장 기록을 프록시로 보내는 플러그인 메시지 채널 — 프록시(Velocity 플러그인)가 받아 방장 연결로 올린다. */
    static final String CHANNEL = "instant-p2p:hostlog";
    private final java.util.concurrent.ConcurrentLinkedQueue<String> pending = new java.util.concurrent.ConcurrentLinkedQueue<>();

    @Override
    public void onEnable() {
        online.set(Bukkit.getOnlinePlayers().size());
        ServerRoomService svc = new ServerRoomService(new Platform());
        this.service = svc;
        getServer().getPluginManager().registerEvents(this, this);
        registerLoginCheck();
        var cmd = getCommand("p2p");
        if (cmd != null) cmd.setExecutor(new P2pCommand());
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        getServer().getPluginManager().registerEvents(new HostLogListener(() -> service), this);
        // 시그널링·계정 확인을 기다리므로 서버 시작을 막지 않게 따로 돌린다 — 못 열어도 서버는 정상으로 뜬다
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                svc.start();
            } catch (Exception e) {
                getLogger().warning("[instant-p2p] 터널을 열지 못했다(서버는 그대로 동작한다): " + e.getMessage());
            }
        });
    }

    @Override
    public void onDisable() {
        ServerRoomService svc = service;
        service = null;
        if (svc != null) svc.stop();
    }

    /**
     * 프록시 전달이 켜져 있는가 — 켜져 있으면 접속자는 프록시를 거쳐 온다. Paper 설정 파일을 직접 읽는다(config/paper-global.yml 의
     * proxies.velocity.enabled, spigot.yml 의 settings.bungeecord) — 설정 API 는 제거 예정이라 쓰지 않는다.
     */
    private boolean behindProxy() {
        return flag("config/paper-global.yml", "proxies.velocity.enabled") || flag("spigot.yml", "settings.bungeecord");
    }

    private static boolean flag(String file, String path) {
        File f = new File(file);
        return f.isFile() && org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f).getBoolean(path);
    }

    // ── 접속 인원 ───────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        flushPending(); // 접속자가 없어 못 보낸 기록이 있으면 이제 보낸다
        UUID id = e.getPlayer().getUniqueId();
        if (kicked.contains(id)) return;
        recount(1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        if (kicked.remove(e.getPlayer().getUniqueId())) {
            e.quitMessage(null);
            return;
        }
        recount(2); // 나가는 사람은 목록에서 빠진 다음에 센다
    }

    private void recount(long delayTicks) {
        getServer().getScheduler().runTaskLater(this, () -> {
            online.set(Bukkit.getOnlinePlayers().size());
            ServerRoomService svc = service;
            if (svc != null) svc.playerCountChanged();
        }, delayTicks);
    }

    // ── IP 밴 — 접속자는 서버에 127.0.0.1:포트 로 보이고, 코어가 그 포트로 실제 IP 를 찾는다(IP 는 여기로 나오지 않는다) ──

    /** 로그인 검증 이벤트가 있는 Paper 는 월드에 들어오기 전에 막고, 없는 옛 Paper 는 입장 직후 내보내며 입장·퇴장 메시지를 숨긴다. */
    private void registerLoginCheck() {
        try {
            Class.forName("io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent");
            getServer().getPluginManager().registerEvents(new ValidateLogin(() -> service), this);
        } catch (ClassNotFoundException e) {
            getServer().getPluginManager().registerEvents(new JoinCheck(), this);
        }
    }

    /** 옛 Paper 용 — 입장 직후 확인해 막는다. */
    private final class JoinCheck implements Listener {
        @EventHandler(priority = EventPriority.LOWEST)
        public void onJoin(PlayerJoinEvent e) {
            ServerRoomService svc = service;
            Player p = e.getPlayer();
            InetSocketAddress a = p.getAddress();
            if (svc == null || a == null) return;
            String why = svc.loginCheck(a.getPort());
            if (why == null) return;
            kicked.add(p.getUniqueId());
            e.joinMessage(null);
            p.kick(Component.text(why));
        }
    }

    // ── 콘솔 명령 ───────────────────────────────────────────────────────────

    private final class P2pCommand implements CommandExecutor {
        @Override
        public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
            if (!(sender instanceof ConsoleCommandSender)) { // 플레이어는 못 쓴다 — 권한 시스템이 서버마다 달라서 일단 콘솔만
                sender.sendMessage("This command is console-only.");
                return true;
            }
            ServerRoomService svc = service;
            if (svc == null) { reply(sender, List.of("아직 시작 전이다")); return true; }
            String sub = args.length > 0 ? args[0] : "status";
            switch (sub) {
                case "status" -> reply(sender, withProxyNote(svc.status()));
                case "reload" -> async(sender, () -> {
                    try {
                        svc.stop();
                        svc.start();
                        return svc.status();
                    } catch (Exception e) {
                        return List.of("다시 열지 못했다: " + e.getMessage());
                    }
                });
                case "regenerate" -> async(sender, () -> {
                    try {
                        return List.of("새 초대 코드: " + svc.regenerateCode() + " (옛 코드는 닫혔다)");
                    } catch (Exception e) {
                        return List.of("바꾸지 못했다: " + e.getMessage());
                    }
                });
                case "login" -> reply(sender, svc.loginStart());
                case "logout" -> async(sender, svc::logout);
                case "consent" -> {
                    if (args.length > 1 && "accept".equals(args[1])) async(sender, svc::consentAccept);
                    else reply(sender, svc.consentInfo());
                }
                case "ipban" -> reply(sender, args.length > 1 ? svc.ipBan(args[1]) : List.of("사용법: p2p ipban <접속자 이름>"));
                case "ipunban" -> reply(sender, args.length > 1 ? svc.ipUnban(args[1]) : List.of("사용법: p2p ipunban <태그>"));
                case "iplist" -> reply(sender, svc.ipList());
                default -> reply(sender, List.of("사용법: p2p status|reload|regenerate|login|logout|consent [accept]|ipban <이름>|ipunban <태그>|iplist"));
            }
            return true;
        }
    }

    private void flushPending() {
        Player any = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        if (any == null) return;
        String m;
        while ((m = pending.poll()) != null) any.sendPluginMessage(this, CHANNEL, m.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private List<String> withProxyNote(List<String> lines) {
        ServerRoomService s = service;
        if (s == null || !s.isBackend()) return lines;
        java.util.ArrayList<String> out = new java.util.ArrayList<>(lines);
        out.add("프록시 뒤: 이 서버는 터널을 열지 않는다 — 방장 기록만 프록시로 보내고, 터널·하트비트는 프록시의 플러그인이 한다");
        return out;
    }

    /** 네트워크를 기다리는 일은 서버 스레드를 막지 않게 따로 돌리고, 결과를 같은 콘솔에 보낸다. */
    private void async(CommandSender sender, Supplier<List<String>> job) {
        reply(sender, List.of("처리 중 — 결과는 곧 이 콘솔에 나온다"));
        getServer().getScheduler().runTaskAsynchronously(this, () -> reply(sender, job.get()));
    }

    private static void reply(CommandSender sender, List<String> lines) {
        for (String l : lines) sender.sendMessage(l);
    }

    // ── 코어가 서버에 묻는 것 ───────────────────────────────────────────────

    private final class Platform implements ServerPlatform {
        @Override public String name() { return "paper"; }

        @Override public boolean behindProxy() { return KfcudpPaper.this.behindProxy(); }

        /** 기록을 프록시로 — 플러그인 메시지는 접속자 연결을 타고 가므로 서버 스레드에서 보내고, 접속자가 없으면 쌓아 두었다 다음 접속 때 보낸다. */
        @Override public boolean sendToProxy(String eventJson) {
            if (pending.size() < 500) pending.add(eventJson);
            if (isEnabled()) getServer().getScheduler().runTask(KfcudpPaper.this, KfcudpPaper.this::flushPending);
            return true;
        }

        @Override public String modVersion() { return getPluginMeta().getVersion(); }

        @Override public String mcVersion() { return Bukkit.getMinecraftVersion(); }

        @Override public Path configDir() { return getDataFolder().toPath(); }

        @Override public String defaultTarget() {
            String ip = Bukkit.getIp();
            return (ip == null || ip.isBlank() || "0.0.0.0".equals(ip) ? "127.0.0.1" : ip) + ":" + Bukkit.getPort();
        }

        /** 터널 접속자의 서버 쪽 로컬 포트(127.0.0.1:포트 의 포트) — 코어가 IP 밴에 쓴다. 명령(서버 스레드)에서만 부른다. */
        @Override public Integer playerLocalPort(String name) {
            Player p = Bukkit.getPlayerExact(name);
            InetSocketAddress a = p == null ? null : p.getAddress();
            return a == null ? null : a.getPort();
        }

        @Override public int onlinePlayers() { return online.get(); } // 서버에 실제로 접속한 사람 전부(서버 스레드가 센 값)

        @Override public int maxPlayers() { return Bukkit.getMaxPlayers(); }

        /** server.properties 의 enforce-secure-profile(기본 켜짐) — 서명 채팅을 강제하는 서버만 공개 목록 조건을 맞춘다. */
        @Override public boolean signedChatEnforced() {
            Properties p = new Properties();
            File f = new File("server.properties");
            if (f.isFile()) {
                try (FileInputStream in = new FileInputStream(f)) {
                    p.load(in);
                } catch (Exception ignored) { // 못 읽으면 기본값
                }
            }
            return Boolean.parseBoolean(p.getProperty("enforce-secure-profile", "true")) && Bukkit.getOnlineMode();
        }

        @Override public void log(String level, String message) {
            if ("WARN".equals(level)) getLogger().warning("[instant-p2p] " + message);
            else getLogger().info("[instant-p2p] " + message);
        }
    }
}
