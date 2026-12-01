package kfc.udp.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import kfc.udp.core.server.ServerPlatform;
import kfc.udp.core.server.ServerRoomService;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
//? if >=26.1 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
*///?} else {
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginNetworkHandler;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
//?}

/**
 * Fabric 전용 서버(dedicated server)용 진입점 — 서버의 포트를 고정 초대 코드의 QUIC 터널로 열어, 포트 포워딩 없이 접속하게 한다.
 * 클라이언트 모드와 같은 jar 안에 있고(진입점만 다르다), 마인크래프트를 아는 부분은 이 파일뿐이다 — 방 열기·설정·하트비트는 코어(core.server)가 한다.
 * <p>
 * 공개 방 목록의 인원수는 <b>서버에 실제로 접속해 있는 사람 수</b>다(P2P 로 들어온 사람만 세지 않는다) — 직접 포트로 들어온 사람도 포함한다.
 * 설정은 {@code config/instant-p2p/p2p-server.json}, 명령은 콘솔에서만 쓴다({@code /p2p status|regenerate|reload|login|logout|consent|ipban|ipunban|iplist}).
 * Velocity 같은 프록시 뒤에서는 이 모드를 설치하지 않거나 설정의 {@code enabled} 를 끈다 — 터널은 한 곳(프록시)에서만 연다.
 */
public final class KfcudpServer implements DedicatedServerModInitializer {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-server");
    /** 개발 환경 전용 — 오프라인(online-mode=false) 시험 서버는 서명 채팅을 못 쓰므로 "서명됨"으로 알린다(-Dkfcudp.dev.signed=true). 배포 서버에서는 켜지지 않는다. */
    private static final boolean DEV_SIGNED = FabricLoader.getInstance().isDevelopmentEnvironment() && Boolean.getBoolean("kfcudp.dev.signed");

    /** NeoForge 에서 도는지(통합 호환 계층의 진입점 클래스가 있으면 그렇다). */
    private static final boolean NEO = isNeo();

    private static boolean isNeo() {
        try {
            Class.forName("kfc.udp.neoforge.KfcudpNeoForge", false, KfcudpServer.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private volatile ServerRoomService service;
    private volatile MinecraftServer server;

    @Override
    public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(this::onStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> stopService());
        // 접속자 수가 바뀌면 공개 방 목록의 인원을 바로 갱신한다 — 나가는 사람은 목록에서 빠진 다음 틱에 센다
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> s.execute(this::playersChanged));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> s.execute(() -> s.execute(this::playersChanged)));
        registerLoginCheck();
        ProxyChannel.register();                 // 프록시 뒤 백엔드가 방장 기록을 보내는 통로
        ServerHostLog.register(() -> service);   // 방장 기록 수집
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
    }

    private void onStarted(MinecraftServer s) {
        this.server = s;
        ServerPlatform platform = new Platform(s);
        ServerRoomService svc = new ServerRoomService(platform);
        this.service = svc;
        // 시그널링·계정 확인을 기다리므로 서버 시작을 막지 않게 따로 돌린다 — 못 열어도 서버는 정상으로 뜬다
        Thread t = new Thread(() -> {
            try {
                svc.start();
            } catch (Exception e) {
                LOG.warn("[instant-p2p] 터널을 열지 못했다(서버는 그대로 동작한다): {}", e.getMessage());
            }
        }, "instant-p2p-server-start");
        t.setDaemon(true);
        t.start();
    }

    private void stopService() {
        ServerRoomService svc = service;
        service = null;
        if (svc != null) svc.stop();
    }

    private void playersChanged() {
        ServerRoomService svc = service;
        if (svc != null) svc.playerCountChanged();
    }

    // ── 명령(콘솔 전용) ─────────────────────────────────────────────────────

    //? if >=26.1 {
    /*private void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("p2p").requires(src -> src.getEntity() == null)
                .then(Commands.literal("status").executes(c -> reply(c, status())))
                .then(Commands.literal("reload").executes(c -> reply(c, async(this::reload))))
                .then(Commands.literal("regenerate").executes(c -> reply(c, async(this::regenerate))))
                .then(Commands.literal("login").executes(c -> reply(c, call(ServerRoomService::loginStart))))
                .then(Commands.literal("logout").executes(c -> reply(c, async(() -> call(ServerRoomService::logout)))))
                .then(Commands.literal("consent").executes(c -> reply(c, call(ServerRoomService::consentInfo)))
                        .then(Commands.literal("accept").executes(c -> reply(c, async(() -> call(ServerRoomService::consentAccept))))))
                .then(Commands.literal("ipban").then(Commands.argument("player", StringArgumentType.word())
                        .executes(c -> reply(c, call(s -> s.ipBan(StringArgumentType.getString(c, "player")))))))
                .then(Commands.literal("ipunban").then(Commands.argument("tag", StringArgumentType.word())
                        .executes(c -> reply(c, call(s -> s.ipUnban(StringArgumentType.getString(c, "tag")))))))
                .then(Commands.literal("iplist").executes(c -> reply(c, call(ServerRoomService::ipList)))));
    }

    private int reply(CommandContext<CommandSourceStack> c, java.util.List<String> lines) {
        for (String l : lines) c.getSource().sendSuccess(() -> Component.literal(l), false);
        return 1;
    }
    *///?} else {
    private void registerCommands(CommandDispatcher<ServerCommandSource> d) {
        d.register(CommandManager.literal("p2p").requires(src -> src.getEntity() == null)
                .then(CommandManager.literal("status").executes(c -> reply(c, status())))
                .then(CommandManager.literal("reload").executes(c -> reply(c, async(this::reload))))
                .then(CommandManager.literal("regenerate").executes(c -> reply(c, async(this::regenerate))))
                .then(CommandManager.literal("login").executes(c -> reply(c, call(ServerRoomService::loginStart))))
                .then(CommandManager.literal("logout").executes(c -> reply(c, async(() -> call(ServerRoomService::logout)))))
                .then(CommandManager.literal("consent").executes(c -> reply(c, call(ServerRoomService::consentInfo)))
                        .then(CommandManager.literal("accept").executes(c -> reply(c, async(() -> call(ServerRoomService::consentAccept))))))
                .then(CommandManager.literal("ipban").then(CommandManager.argument("player", StringArgumentType.word())
                        .executes(c -> reply(c, call(s -> s.ipBan(StringArgumentType.getString(c, "player")))))))
                .then(CommandManager.literal("ipunban").then(CommandManager.argument("tag", StringArgumentType.word())
                        .executes(c -> reply(c, call(s -> s.ipUnban(StringArgumentType.getString(c, "tag")))))))
                .then(CommandManager.literal("iplist").executes(c -> reply(c, call(ServerRoomService::ipList)))));
    }

    private int reply(CommandContext<ServerCommandSource> c, java.util.List<String> lines) {
        for (String l : lines) c.getSource().sendFeedback(() -> Text.literal(l), false);
        return 1;
    }
    //?}

    /** 네트워크를 기다리는 일(재로드·코드 재생성)은 서버 스레드를 막지 않게 따로 돌리고, 결과는 콘솔 로그로 남긴다. */
    private java.util.List<String> async(java.util.function.Supplier<java.util.List<String>> job) {
        Thread t = new Thread(() -> job.get().forEach(l -> LOG.info("[instant-p2p] {}", l)), "instant-p2p-server-cmd");
        t.setDaemon(true);
        t.start();
        return java.util.List.of("처리 중 — 결과는 콘솔 로그에 나온다");
    }

    private java.util.List<String> call(java.util.function.Function<ServerRoomService, java.util.List<String>> f) {
        ServerRoomService svc = service;
        return svc == null ? java.util.List.of("아직 시작 전이다") : f.apply(svc);
    }

    private java.util.List<String> status() {
        ServerRoomService svc = service;
        return svc == null ? java.util.List.of("아직 시작 전이다") : svc.status();
    }

    private java.util.List<String> reload() {
        ServerRoomService svc = service;
        if (svc == null) return java.util.List.of("아직 시작 전이다");
        try {
            svc.stop();
            svc.start(); // 설정 파일을 다시 읽고 연다
            return svc.status();
        } catch (Exception e) {
            return java.util.List.of("다시 열지 못했다: " + e.getMessage());
        }
    }

    private java.util.List<String> regenerate() {
        ServerRoomService svc = service;
        if (svc == null) return java.util.List.of("아직 시작 전이다");
        try {
            return java.util.List.of("새 초대 코드: " + svc.regenerateCode() + " (옛 코드는 닫혔다)");
        } catch (Exception e) {
            return java.util.List.of("바꾸지 못했다: " + e.getMessage());
        }
    }

    // ── IP 밴 — 로그인 맨 앞(월드에 들어오기 전)에서 확인한다 — 입장·퇴장 채팅이 안 뜬다. 접속자는 서버에 127.0.0.1:포트 로 보이고, 코어가 그 포트로 실제 IP 를 찾는다 ──
    // 로그인 핸들러의 connection 필드는 패키지 전용이라 리플렉션으로 읽는다(필드 이름은 실행 환경의 매핑에 맞춰 푼다). 못 읽으면 시작 때 경고한다.

    //? if >=26.1 {
    /*private static final Class<?> LOGIN_HANDLER = ServerLoginPacketListenerImpl.class;
    private static final Class<?> CONNECTION = net.minecraft.network.Connection.class;
    private static java.net.SocketAddress remoteOf(Object connection) { return ((net.minecraft.network.Connection) connection).getRemoteAddress(); }
    private static void kick(ServerLoginPacketListenerImpl handler, String why) { handler.disconnect(Component.literal(why)); }
    *///?} else {
    private static final Class<?> LOGIN_HANDLER = ServerLoginNetworkHandler.class;
    private static final Class<?> CONNECTION = net.minecraft.network.ClientConnection.class;
    private static java.net.SocketAddress remoteOf(Object connection) { return ((net.minecraft.network.ClientConnection) connection).getAddress(); }
    private static void kick(ServerLoginNetworkHandler handler, String why) { handler.disconnect(Text.literal(why)); }
    //?}

    /** 연결 필드를 이름이 아니라 타입으로 찾는다 — 클래스 리터럴은 빌드가 실행 환경의 매핑으로 바꿔 주므로 개발·배포 어디서나 맞다. */
    private static java.lang.reflect.Field loginConnectionField() {
        for (java.lang.reflect.Field f : LOGIN_HANDLER.getDeclaredFields()) {
            if (CONNECTION.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                return f;
            }
        }
        LOG.warn("[instant-p2p] 로그인 연결 정보를 읽지 못해 IP 밴이 꺼진다(연결 필드를 못 찾았다)");
        return null;
    }

    private void registerLoginCheck() {
        java.lang.reflect.Field conn = loginConnectionField();
        if (conn == null) return;
        ServerLoginConnectionEvents.QUERY_START.register((handler, srv, sender, sync) -> {
            ServerRoomService svc = service;
            if (svc == null) return;
            try {
                if (!(remoteOf(conn.get(handler)) instanceof java.net.InetSocketAddress a)) return;
                String why = svc.loginCheck(a.getPort());
                if (why != null) kick(handler, why);
            } catch (IllegalAccessException | RuntimeException e) {
                LOG.warn("[instant-p2p] IP 밴 확인에 실패했다: {}", e.toString());
            }
        });
    }

    // ── 코어가 서버에 묻는 것 ───────────────────────────────────────────────

    private static final class Platform implements ServerPlatform {
        private final MinecraftServer s;

        Platform(MinecraftServer s) { this.s = s; }

        @Override public String name() { return NEO ? "neoforge-server" : "fabric-server"; }

        /** 프록시 뒤 백엔드(설정의 role=backend)가 방장 기록을 프록시로 보낸다 — 플러그인 메시지는 서버 스레드에서 보낸다. */
        @Override public boolean sendToProxy(String eventJson) {
            s.execute(() -> ProxyChannel.send(s, eventJson));
            return true;
        }

        @Override public String modVersion() {
            return FabricLoader.getInstance().getModContainer("instant-p2p")
                    .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        }

        @Override public String mcVersion() {
            return FabricLoader.getInstance().getModContainer("minecraft")
                    .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        }

        @Override public Path configDir() { return FabricLoader.getInstance().getConfigDir().resolve("instant-p2p"); }

        //? if >=26.1 {
        /*@Override public Integer playerLocalPort(String name) {
            net.minecraft.server.level.ServerPlayer p = s.getPlayerList().getPlayerByName(name);
            return p != null && p.connection.getRemoteAddress() instanceof java.net.InetSocketAddress a ? a.getPort() : null;
        }
        @Override public String defaultTarget() { return "127.0.0.1:" + s.getPort(); }
        @Override public int onlinePlayers() { return s.getPlayerCount(); }   // 서버에 실제로 접속한 사람 전부
        @Override public int maxPlayers() { return s.getMaxPlayers(); }
        @Override public boolean signedChatEnforced() { return s.enforceSecureProfile() || DEV_SIGNED; }
        *///?} else {
        @Override public Integer playerLocalPort(String name) {
            net.minecraft.server.network.ServerPlayerEntity p = s.getPlayerManager().getPlayer(name);
            return p != null && p.networkHandler.getConnectionAddress() instanceof java.net.InetSocketAddress a ? a.getPort() : null;
        }
        @Override public String defaultTarget() { return "127.0.0.1:" + s.getServerPort(); }
        @Override public int onlinePlayers() { return s.getCurrentPlayerCount(); }   // 서버에 실제로 접속한 사람 전부
        @Override public int maxPlayers() { return s.getMaxPlayerCount(); }
        @Override public boolean signedChatEnforced() { return s.shouldEnforceSecureProfile() || DEV_SIGNED; }
        //?}

        @Override public void log(String level, String message) {
            if ("WARN".equals(level)) LOG.warn("[instant-p2p] {}", message);
            else LOG.info("[instant-p2p] {}", message);
        }
    }
}
