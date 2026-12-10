package kfc.udp.client.room;

import kfc.udp.client.*;
import kfc.udp.client.room.*;
import kfc.udp.client.gui.room.PauseMenu;
import kfc.udp.core.room.HostRoom;
import kfc.udp.core.room.HostNotices;
import static kfc.udp.client.room.RoomHosting.*;
import static kfc.udp.core.room.HostRoom.*;
import static kfc.udp.core.room.GuestRoom.*;
import kfc.udp.core.moderation.AdmitList;
import kfc.udp.core.moderation.WhiteList;
import kfc.udp.core.moderation.BanList;

import kfc.udp.client.gui.room.CustomRoomScreen;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.client.moderation.P2PWhitelistManager;
import kfc.udp.core.quic.QuicBridge;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import kfc.udp.client.gui.room.RoomListScreen;
import kfc.udp.client.gui.room.RoomWizardScreen;
//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/** 버전마다 이름·모양이 다른 클라이언트·통합 서버 API 묶음 — 다른 파일이 본문을 한 벌만 두게 한다. */
public final class McClient {

    private McClient() {}

    // 26.3부터 publishServer에서 게임 모드 인자가 빠졌다 — 접속자 게임 모드는 IntegratedServerMaxPlayersMixin이
    // getForcedGameType을 가로채 방 게임 모드(activeGameMode)로 돌려준다.
    //? if >=26.3 {
    /*public static boolean kfcudp$publishServer(net.minecraft.client.server.IntegratedServer server,
            net.minecraft.world.level.GameType gameMode, boolean allowCheats, int lanPort) {
        return server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, allowCheats, lanPort);
    }
    *///?}
    //? if >=26.2 <26.3 {
    /*public static boolean kfcudp$publishServer(net.minecraft.client.server.IntegratedServer server,
            net.minecraft.world.level.GameType gameMode, boolean allowCheats, int lanPort) {
        return server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, gameMode, allowCheats, lanPort);
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*public static boolean kfcudp$publishServer(net.minecraft.client.server.IntegratedServer server,
            net.minecraft.world.level.GameType gameMode, boolean allowCheats, int lanPort) {
        return server.publishServer(gameMode, allowCheats, lanPort);
    }
    *///?}

    // 바닐라 "Open to LAN"으로 이미 열려 있어 publishServer를 다시 못 부르는 경우(재바인드 실패) 접속자
    // 명령어 허용만 값을 갱신하는 경로.
    //
    // 월드 설정(WorldData#allowCommands)은 어느 버전에서도 건드리지 않는다 — 그건 level.dat에 저장돼서 방
    // 옵션 하나가 싱글 월드의 치트 설정을 영구히 바꿔버린다(랜 서버는 임시 값만 쓴다). 방장 치트는 월드 설정
    // 그대로 따라가고, 방 옵션은 접속자에게만 적용된다.
    //? if >=26.3 {
    /*public static void kfcudp$applyGuestCommandAccess(net.minecraft.client.server.IntegratedServer server, boolean allowCheats) {
        // 26.3은 이 값이 월드 설정과 함께 봐야 효력이 있어서, 접속자 권한 자체는
        // IntegratedServerMaxPlayersMixin이 방 옵션(activeAllowCheats)으로 답한다. 여기선 권한 재전송만 유발한다.
        // 값을 먼저 바꿔야 한다 — setGuestCommandAccess가 안에서 곧바로 전원 권한을 재전송하는데
        // (updatePermissions), 믹스인 동기화 훅은 TAIL이라 그때 옛 값이 나갔다. 그래서 켜도 안 되고
        // 꺼도 되는, 한 박자 늦은 권한이 재접속할 때까지 남았다.
        activeAllowCheats = allowCheats;
        server.setGuestCommandAccess(allowCheats);
    }
    *///?}
    //? if >=26.2 <26.3 {
    /*public static void kfcudp$applyGuestCommandAccess(net.minecraft.client.server.IntegratedServer server, boolean allowCheats) {
        server.getPlayerList().setAllowCommandsForAllPlayers(allowCheats);
        // 최초 publishServer() 때 한 번만 세팅되고 그 뒤론 아무도 안 건드려서, 나중에 PlayerList 값만
        // 갱신해도 다음 재전파 때 최초 값으로 되돌아간다 — 캐시 필드 자체도 같이 갱신해야 한다.
        server.setCommandsAllowedForOtherPlayers(allowCheats);
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*public static void kfcudp$applyGuestCommandAccess(net.minecraft.client.server.IntegratedServer server, boolean allowCheats) {
        server.getPlayerList().setAllowCommandsForAllPlayers(allowCheats);
        // 26.1.x는 PlayerList#isOp가 방장에 대해 allowCommandsForAllPlayers로도 폴백하므로
        // 별도 처리가 필요 없다.
    }
    *///?}

    // 이미 열려 있는 방의 접속자 게임 모드 갱신. 26.3은 그 필드가 없어져 IntegratedServerMaxPlayersMixin이
    // activeGameMode를 읽어 가므로 할 일이 없다.
    //? if >=26.3 {
    /*public static void kfcudp$setGuestGameMode(net.minecraft.client.server.IntegratedServer server, GameType gameMode) {}
    *///?}
    //? if >=26.1 <26.3 {
    /*public static void kfcudp$setGuestGameMode(net.minecraft.client.server.IntegratedServer server, GameType gameMode) {
        ((kfc.udp.client.mixin.host.IntegratedServerAccessor) server).kfcudp$setForcedGameMode(gameMode);
    }
    *///?}

    // 26.2부터 Minecraft#screen 필드가 없어지고 Minecraft#gui(Gui)로 화면 상태가
    // 옮겨갔다(javap로 확인) — 지금 떠 있는 화면을 물어보는 코드가 여러 군데(ESC
    // 인원 표시 실시간 갱신 등)라 여기 한 곳에서만 버전을 가른다.
    //? if >=26.2 {
    /*public static net.minecraft.client.gui.screens.Screen kfcudp$currentScreen(net.minecraft.client.Minecraft client) {
        return client.gui.screen();
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*public static net.minecraft.client.gui.screens.Screen kfcudp$currentScreen(net.minecraft.client.Minecraft client) {
        return client.screen;
    }
    *///?}

    // ── 에라별로 이름만 다른 클라이언트·서버 API 묶음 ────────────────────────────────
    // 이게 있어야 startCustomRoom/openRoomNow 같은 긴 본문을 에라별로 복붙하지 않고 한 벌만
    // 둘 수 있다(본문 공용, 시그니처 줄만 분기 — P2PBanManager의 명령어 실행부와 같은 방식).
    // 채팅 컴포넌트 생성(Text/Component)은 P2PBanManager.msg/msgKey를 그대로 쓴다.
    //? if >=26.1 {
    /*public static IntegratedServer kfcudp$hostServer(Minecraft client) {
        return client.getSingleplayerServer();
    }

    public static void kfcudp$tell(Minecraft client, net.minecraft.network.chat.Component text) {
        if (client.player != null) client.player.sendSystemMessage(text);
    }

    public static void kfcudp$closeScreenAndGrab(Minecraft client) {
        client.setScreenAndShow(null);
        client.mouseHandler.grabMouse();
    }

    public static void kfcudp$setScreen(Minecraft client, net.minecraft.client.gui.screens.Screen screen) {
        client.setScreenAndShow(screen);
    }

    public static int kfcudp$playerCount(IntegratedServer server) {
        return server.getPlayerCount();
    }

    public static boolean kfcudp$isPublished(IntegratedServer server) {
        return server.isPublished();
    }

    public static int kfcudp$lanPort(IntegratedServer server) {
        return server.getPort();
    }

    public static int kfcudp$freePort() {
        return net.minecraft.util.HttpUtil.getAvailablePort();
    }

    // 1.21.5~1.21.8 전용 경로(PlayerManagerAccessor) — 그 뒤로는 정원을 서버가 안 들고 있어서 할 일이 없다.
    public static void kfcudp$setMaxPlayers(IntegratedServer server, int maxPlayers) {}

    public static void kfcudp$sendCommandTrees(IntegratedServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            server.getPlayerList().sendPlayerPermissionLevel(sp); // 권한 레벨 + 명령어 트리
        }
    }

    public static java.util.UUID kfcudp$uuid(net.minecraft.world.entity.player.Player player) {
        return player.getUUID();
    }

    // 내 모드가 배포본보다 낮으면 채팅 안내(서버 version.json 의 notice 가 있으면 다음 줄에), 아니면 null.
    // (이 구역은 Stonecutter 가 주석으로 감싸므로 블록 주석을 쓰면 안 된다)
    public static net.minecraft.network.chat.Component kfcudp$outdatedMessage() {
        if (!kfc.udp.core.signaling.ModVersionCheck.isOutdated()) return null;
        // 서명 확인된 새 버전이 있으면 둘째 줄에 [클릭하여 업데이트] 하나만(다운로드 링크 없음, 앞에 공백 없이), 없으면 예전 안내 글자만
        boolean pending = kfc.udp.core.signaling.ModVersionCheck.updatePending();
        net.minecraft.network.chat.MutableComponent m = net.minecraft.network.chat.Component.translatable(
                pending ? "instant-p2p.msg.outdated_short" : "instant-p2p.msg.outdated", kfc.udp.core.config.P2PConfig.MOD_VERSION,
                kfc.udp.core.signaling.ModVersionCheck.latestVersion());
        if (pending) m.append("\n").append(net.minecraft.network.chat.Component.translatable("instant-p2p.msg.outdated_update_click")
                .setStyle(kfcudp$runOnClick(Style.EMPTY.withColor(ChatFormatting.AQUA).withUnderlined(true), "/ip2p_update")));
        String n = kfc.udp.core.signaling.ModVersionCheck.notice();
        if (!n.isBlank()) m.append("\n§7" + n);
        return m;
    }

    public static net.minecraft.network.chat.Component kfcudp$inviteMessage(String code) {
        return net.minecraft.network.chat.Component.empty()
                .append(net.minecraft.network.chat.Component.translatable("instant-p2p.msg.invite_prefix"))
                .append(net.minecraft.network.chat.Component.translatable("instant-p2p.msg.invite_copy").setStyle(Style.EMPTY
                        .withColor(ChatFormatting.YELLOW)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.CopyToClipboard(code))));
    }
    *///?} else {
    public static IntegratedServer kfcudp$hostServer(MinecraftClient client) {
        return client.getServer();
    }

    public static void kfcudp$tell(MinecraftClient client, Text text) {
        if (client.player != null) client.player.sendMessage(text, false);
    }

    public static void kfcudp$closeScreenAndGrab(MinecraftClient client) {
        client.setScreen(null);
        client.mouse.lockCursor();
    }

    public static void kfcudp$setScreen(MinecraftClient client, Screen screen) {
        client.setScreen(screen);
    }

    public static int kfcudp$playerCount(IntegratedServer server) {
        return server.getCurrentPlayerCount();
    }

    public static boolean kfcudp$isPublished(IntegratedServer server) {
        return server.isRemote();
    }

    public static int kfcudp$lanPort(IntegratedServer server) {
        return server.getServerPort();
    }

    public static int kfcudp$freePort() {
        return net.minecraft.util.NetworkUtils.findLocalPort();
    }

    public static void kfcudp$setMaxPlayers(IntegratedServer server, int maxPlayers) {
        //? if <1.21.9 {
        // 1.21.5~1.21.8: PlayerManager#maxPlayers는 생성자에서만 정해지는 final 필드라
        // PlayerManagerAccessor(Mixin @Accessor)로 직접 덮어써야 실제로 8명 이상 들어올 수 있다.
        ((kfc.udp.client.mixin.host.PlayerManagerAccessor) server.getPlayerManager())
                .kfcudp$setMaxPlayers(maxPlayers);
        //?}
    }

    public static void kfcudp$sendCommandTrees(IntegratedServer server) {
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            server.getPlayerManager().sendCommandTree(sp); // 권한 레벨 + 명령어 트리
        }
    }

    public static java.util.UUID kfcudp$uuid(net.minecraft.entity.player.PlayerEntity player) {
        return player.getUuid();
    }

    /** 내 모드가 배포본보다 낮으면 채팅 안내(서버 version.json 의 notice 가 있으면 다음 줄에), 아니면 null. */
    public static Text kfcudp$outdatedMessage() {
        if (!kfc.udp.core.signaling.ModVersionCheck.isOutdated()) return null;
        // 서명 확인된 새 버전이 있으면 둘째 줄에 [클릭하여 업데이트] 하나만(다운로드 링크 없음, 앞에 공백 없이), 없으면 예전 안내 글자만
        boolean pending = kfc.udp.core.signaling.ModVersionCheck.updatePending();
        net.minecraft.text.MutableText m = Text.translatable(pending ? "instant-p2p.msg.outdated_short" : "instant-p2p.msg.outdated",
                kfc.udp.core.config.P2PConfig.MOD_VERSION, kfc.udp.core.signaling.ModVersionCheck.latestVersion());
        if (pending) m.append("\n").append(Text.translatable("instant-p2p.msg.outdated_update_click")
                .setStyle(kfcudp$runOnClick(Style.EMPTY.withColor(Formatting.AQUA).withUnderline(true), "/ip2p_update")));
        String n = kfc.udp.core.signaling.ModVersionCheck.notice();
        if (!n.isBlank()) m.append("\n§7" + n);
        return m;
    }

    public static Text kfcudp$inviteMessage(String code) {
        return Text.empty()
                .append(Text.translatable("instant-p2p.msg.invite_prefix"))
                .append(Text.translatable("instant-p2p.msg.invite_copy").setStyle(kfcudp$copyOnClick(Style.EMPTY
                        .withColor(Formatting.YELLOW)
                        .withUnderline(true), code)));
    }
    //?}

    // 방 종료 경로(closeRoomFromMenu/closeRoomCompletely/closeRoomGracefully/kickBlockedPlayer)
    // 공용 — 여기도 에라 차이가 API 이름뿐이라 본문을 한 벌로 둔다.
    //? if >=26.1 {
    /*public static Minecraft kfcudp$client() {
        return Minecraft.getInstance();
    }

    // 새 접속만 막고 이미 붙어 있는 연결(방장 포함)은 안 건드린다 — closeRoomCompletely 주석 참고.
    public static void kfcudp$stopListening(IntegratedServer server) {
        server.getConnection().stop();
    }

    public static GameType kfcudp$defaultGameMode() {
        return GameType.ADVENTURE;
    }

    public static void kfcudp$showSavingLevelScreen() {
        Minecraft.getInstance().setScreenAndShow(
                new GenericMessageScreen(Component.translatable("menu.savingLevel")));
    }

    // 이미 서버 스레드면 즉시, 아니면 큐잉 후 완료까지 대기 — closeRoomGracefully 주석 참고.
    public static void kfcudp$submitAndJoin(IntegratedServer server, Runnable task) {
        server.executeBlocking(task);
    }

    public static void kfcudp$disconnectGuests(IntegratedServer server, String key) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (P2PBanManager.isHost(server, sp)) continue;
            sp.connection.disconnect(Component.translatable(key));
        }
    }

    public static void kfcudp$disconnectByUuid(IntegratedServer server, java.util.UUID id, String key) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null && !P2PBanManager.isHost(server, sp)) {
            sp.connection.disconnect(Component.translatable(key));
        }
    }
    *///?} else {
    public static MinecraftClient kfcudp$client() {
        return MinecraftClient.getInstance();
    }

    // 새 접속만 막고 이미 붙어 있는 연결(방장 포함)은 안 건드린다 — closeRoomCompletely 주석 참고.
    public static void kfcudp$stopListening(IntegratedServer server) {
        server.getNetworkIo().stop();
    }

    public static GameMode kfcudp$defaultGameMode() {
        return GameMode.ADVENTURE;
    }

    public static void kfcudp$showSavingLevelScreen() {
        MinecraftClient.getInstance().setScreenAndRender(
                new MessageScreen(Text.translatable("menu.savingLevel")));
    }

    // 이미 서버 스레드면 즉시, 아니면 큐잉 후 완료까지 대기 — closeRoomGracefully 주석 참고.
    public static void kfcudp$submitAndJoin(IntegratedServer server, Runnable task) {
        server.submitAndJoin(task);
    }

    public static void kfcudp$disconnectGuests(IntegratedServer server, String key) {
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            if (P2PBanManager.isHost(server, sp)) continue;
            sp.networkHandler.disconnect(Text.translatable(key));
        }
    }

    public static void kfcudp$disconnectByUuid(IntegratedServer server, java.util.UUID id, String key) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        if (sp != null && !P2PBanManager.isHost(server, sp)) {
            sp.networkHandler.disconnect(Text.translatable(key));
        }
    }

    public static Screen kfcudp$currentScreen(MinecraftClient client) {
        return client.currentScreen;
    }
    //?}

    // 바닐라 "Open to LAN"으로 이미 열려 있어 publishServer/openToLan을 다시 못 부르는 경우
    // 접속자 게임 모드·명령어 허용만 값으로 갱신하는 경로 — 26.x는 위 kfcudp$applyGuestCommandAccess/
    // kfcudp$setGuestGameMode 3단 분기가 이미 처리하고, Yarn은 여기서 한 번에 한다.
    //? if <26.1 {
    public static void kfcudp$applyGuestCommandAccess(IntegratedServer server, boolean allowCheats) {
        server.getPlayerManager().setCheatsAllowed(allowCheats);
    }

    public static void kfcudp$setGuestGameMode(IntegratedServer server, GameMode gameMode) {
        ((kfc.udp.client.mixin.host.IntegratedServerAccessor) server).kfcudp$setForcedGameMode(gameMode);
    }

    public static void kfcudp$publishServer(IntegratedServer server, GameMode gameMode, boolean allowCheats, int lanPort) {
        server.openToLan(gameMode, allowCheats, lanPort);
    }
    //?}

    // 초대 코드 채팅의 "클릭하면 복사" 스타일. ClickEvent가 1.21.5부터 레코드(CopyToClipboard)로
    // 바뀌어서 그 전 버전은 Action 생성자를 쓴다.
    //? if >=1.21.5 <26.1 {
    private static Style kfcudp$copyOnClick(Style style, String code) {
        return style.withClickEvent(new ClickEvent.CopyToClipboard(code));
    }
    //?}
    //? if <1.21.5 {
    /*private static Style kfcudp$copyOnClick(Style style, String code) {
        return style.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, code));
    }
    *///?}

    // 구버전 안내의 "누르면 다운로드 페이지" 스타일(url 은 ModVersionCheck 가 https 만 남긴다). 바닐라가 열기 전에 링크 확인 창을 띄운다.
    // OpenUrl 레코드는 1.21.5부터 두 에라가 이름이 같다.
    //? if >=1.21.5 {
    private static Style kfcudp$openOnClick(Style style, String url) {
        return style.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(url)));
    }

    // 채팅에서 눌러 클라이언트 명령을 실행한다(/ip2p_update — UpdateNotifier)
    private static Style kfcudp$runOnClick(Style style, String command) {
        return style.withClickEvent(new ClickEvent.RunCommand(command));
    }
    //?} else {
    /*private static Style kfcudp$openOnClick(Style style, String url) {
        return style.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url));
    }

    private static Style kfcudp$runOnClick(Style style, String command) {
        return style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
    }
    *///?}
}
