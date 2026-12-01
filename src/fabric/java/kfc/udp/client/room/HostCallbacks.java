package kfc.udp.client.room;

import kfc.udp.client.*;
import kfc.udp.client.room.*;
import kfc.udp.client.gui.room.PauseMenu;
import kfc.udp.core.room.HostRoom;
import kfc.udp.core.room.HostNotices;
import static kfc.udp.client.room.RoomHosting.*;
import static kfc.udp.client.room.McClient.*;
import static kfc.udp.client.room.RoomJoin.*;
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
/** 전송·서버가 알려 온 일을 방장·접속자 화면에 보여 주는 곳과 개발 자동 시험 입구. */
public final class HostCallbacks {

    private HostCallbacks() {}

    //? if >=26.1 {
    /*public static void onSignalingState(boolean up, String reason) {
        Minecraft c = Minecraft.getInstance();
        if (!up && reason != null && reason.startsWith("reject:")) { // 서버가 알려 준 사유(제재 등)를 이유와 함께 보여 준다
            String[] p = reason.split(":");
            String text = kfc.udp.core.Reject.message("reject=" + p[1] + (p.length > 2 ? " until=" + p[2] : ""));
            if (text != null) { c.execute(() -> kfcudp$tell(c, Component.literal(text))); return; }
        }
        String key = up ? "instant-p2p.msg.signaling_recovered"
                : "426".equals(reason) ? "instant-p2p.msg.host_outdated"
                : "403".equals(reason) ? "instant-p2p.msg.host_restricted"
                : "401".equals(reason) ? "instant-p2p.msg.host_need_premium"
                : "instant-p2p.msg.signaling_unreachable";
        c.execute(() -> kfcudp$tell(c, Component.translatable(key)));
    }
    // 서버가 방 제목을 걸러냈다 — 목록에 옛 제목이 남아 보이지 않게 공개를 끈다(제목을 고쳐 다시 켜면 된다).
    private static void forcePublicOff() {
        if (!activePublicRoom) return;
        QuicBridge.unpublishPublicRoom();
        activePublicRoom = false;
        QuicBridge.roomInfoChanged();
    }
    // 방 입장 대기(QuicClient.connectWaitingForRoom) — 접속 화면의 상태 글자를 "입장 대기 n/최대"로 바꾸고, 끝나면(0) 바닐라의 "연결 중"으로 되돌린다.
    public static void onRoomBusyWait(int wait, int max) {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> {
            if (!(kfcudp$currentScreen(c) instanceof net.minecraft.client.gui.screens.ConnectScreen screen)) return;
            ((kfc.udp.client.mixin.routing.ConnectScreenAccessor) screen).kfcudp$setStatus(wait > 0
                    ? Component.translatable("instant-p2p.join_room.busy_wait", wait, max)
                    : Component.translatable("connect.connecting"));
        });
    }
    public static void onFloodDefense(boolean on) {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> kfcudp$tell(c, Component.translatable(on ? "instant-p2p.msg.flood_on" : "instant-p2p.msg.flood_off")));
    }
    public static void onServerNotice(String notice) {
        Minecraft c = Minecraft.getInstance();
        if ("unsigned".equals(notice)) c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.unsigned_unlisted")));
        if ("title".equals(notice)) c.execute(() -> { forcePublicOff(); kfcudp$tell(c, Component.translatable("instant-p2p.msg.title_blocked")); });
        if ("quarantine".equals(notice)) c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.room_quarantined")));
        if ("nolog".equals(notice)) c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.room_nolog")));
        if ("update".equals(notice)) kfc.udp.client.update.UpdateNotifier.hint("서버 안내"); // 서버가 재시작됐고 내 모드가 더 낮다 — 서명된 매니페스트를 직접 확인한다
    }

    // 개발 자동 시험(DevAuto) 전용 — 코드로 방에 들어간다.
    public static void devOpenRoomList() { // 방 목록 화면을 바로 연다(DevAuto roomlist) — 화면 모양을 스크린샷으로 볼 때
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> c.setScreenAndShow(new RoomListScreen(kfcudp$currentScreen(c))));
    }

    public static void devOpenPlayers() {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> c.setScreenAndShow(new kfc.udp.client.gui.room.BlockedPlayersScreen(null, true)));
    }

    public static void devJoinRoom(String code) {
        Minecraft c = Minecraft.getInstance();
        joinRoomByCode(c, kfcudp$currentScreen(c), code);
    }

    // 개발 자동 시험(DevAuto) 전용 — 초대 코드 방을 연다.
    public static void devOpenRoom() {
        Minecraft c = Minecraft.getInstance();
        // 개발 계정은 정품 인증을 못 받으니 방의 마크 서버가 인증을 요구하지 않게 한다(접속자도 개발 계정이라 "Invalid session" 으로 거절되던 것) — 개발 환경 전용
        if (c.getSingleplayerServer() != null) { c.getSingleplayerServer().setUsesAuthentication(false); c.getSingleplayerServer().getPlayerList().getPlayers().forEach(p -> p.setGameMode(GameType.CREATIVE)); } // 개발 테스트는 크리에이티브(몹에게 죽지 않게)
        startCustomRoom(c, GameType.CREATIVE, 4, false, Boolean.getBoolean("kfcudp.dev.public"), "dev-test"); // -Dkfcudp.dev.public=true 면 공개 방(공방)으로
    }

    // 구버전 안내를 채팅에 한 번 띄운다(월드 안일 때만 보인다) — UpdateNotifier 가 부른다.
    public static void notifyUpdateChat() {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> {
            var m = kfcudp$outdatedMessage();
            if (m != null) kfcudp$tell(c, m);
        });
    }
    // 방장이 접속자를 다른 서버로 보내려 했다 — TransferBlockMixin 이 막았다.
    public static void onTransferBlocked() {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.transfer_blocked")));
    }
    *///?} else {
    public static void onSignalingState(boolean up, String reason) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (!up && reason != null && reason.startsWith("reject:")) { // 서버가 알려 준 사유(제재 등)를 이유와 함께 보여 준다
            String[] p = reason.split(":");
            String text = kfc.udp.core.Reject.message("reject=" + p[1] + (p.length > 2 ? " until=" + p[2] : ""));
            if (text != null) { c.execute(() -> kfcudp$tell(c, Text.literal(text))); return; }
        }
        String key = up ? "instant-p2p.msg.signaling_recovered"
                : "426".equals(reason) ? "instant-p2p.msg.host_outdated"
                : "403".equals(reason) ? "instant-p2p.msg.host_restricted"
                : "401".equals(reason) ? "instant-p2p.msg.host_need_premium"
                : "instant-p2p.msg.signaling_unreachable";
        c.execute(() -> kfcudp$tell(c, Text.translatable(key)));
    }
    // 서버가 방 제목을 걸러냈다 — 목록에 옛 제목이 남아 보이지 않게 공개를 끈다(제목을 고쳐 다시 켜면 된다).
    private static void forcePublicOff() {
        if (!activePublicRoom) return;
        QuicBridge.unpublishPublicRoom();
        activePublicRoom = false;
        QuicBridge.roomInfoChanged();
    }
    // 방 입장 대기(QuicClient.connectWaitingForRoom) — 접속 화면의 상태 글자를 "입장 대기 n/최대"로 바꾸고, 끝나면(0) 바닐라의 "연결 중"으로 되돌린다.
    public static void onRoomBusyWait(int wait, int max) {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> {
            if (!(kfcudp$currentScreen(c) instanceof net.minecraft.client.gui.screen.multiplayer.ConnectScreen screen)) return;
            ((kfc.udp.client.mixin.routing.ConnectScreenAccessor) screen).kfcudp$setStatus(wait > 0
                    ? Text.translatable("instant-p2p.join_room.busy_wait", wait, max)
                    : Text.translatable("connect.connecting"));
        });
    }
    public static void onFloodDefense(boolean on) {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> kfcudp$tell(c, Text.translatable(on ? "instant-p2p.msg.flood_on" : "instant-p2p.msg.flood_off")));
    }
    public static void onServerNotice(String notice) {
        MinecraftClient c = MinecraftClient.getInstance();
        if ("unsigned".equals(notice)) c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.unsigned_unlisted")));
        if ("title".equals(notice)) c.execute(() -> { forcePublicOff(); kfcudp$tell(c, Text.translatable("instant-p2p.msg.title_blocked")); });
        if ("quarantine".equals(notice)) c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.room_quarantined")));
        if ("nolog".equals(notice)) c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.room_nolog")));
        if ("update".equals(notice)) kfc.udp.client.update.UpdateNotifier.hint("서버 안내"); // 서버가 재시작됐고 내 모드가 더 낮다 — 서명된 매니페스트를 직접 확인한다
    }

    /** 개발 자동 시험(DevAuto) 전용 — 코드로 방에 들어간다. */
    public static void devOpenRoomList() { // 방 목록 화면을 바로 연다(DevAuto roomlist) — 화면 모양을 스크린샷으로 볼 때
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> c.setScreen(new RoomListScreen(c.currentScreen)));
    }

    public static void devOpenPlayers() {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> c.setScreen(new kfc.udp.client.gui.room.BlockedPlayersScreen(null, true)));
    }

    public static void devJoinRoom(String code) {
        MinecraftClient c = MinecraftClient.getInstance();
        joinRoomByCode(c, kfcudp$currentScreen(c), code);
    }

    /** 개발 자동 시험(DevAuto) 전용 — 초대 코드 방을 연다. */
    public static void devOpenRoom() {
        MinecraftClient c = MinecraftClient.getInstance();
        // 개발 계정은 정품 인증을 못 받으니 방의 마크 서버가 인증을 요구하지 않게 한다(접속자도 개발 계정이라 "Invalid session" 으로 거절되던 것) — 개발 환경 전용
        if (c.getServer() != null) { c.getServer().setOnlineMode(false); c.getServer().getPlayerManager().getPlayerList().forEach(p -> p.changeGameMode(GameMode.CREATIVE)); } // 개발 테스트는 크리에이티브(몹에게 죽지 않게)
        startCustomRoom(c, GameMode.CREATIVE, 4, false, Boolean.getBoolean("kfcudp.dev.public"), "dev-test"); // -Dkfcudp.dev.public=true 면 공개 방(공방)으로
    }

    /** 구버전 안내를 채팅에 한 번 띄운다(월드 안일 때만 보인다) — UpdateNotifier 가 부른다. */
    public static void notifyUpdateChat() {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> {
            var m = kfcudp$outdatedMessage();
            if (m != null) kfcudp$tell(c, m);
        });
    }
    // 방장이 접속자를 다른 서버로 보내려 했다 — TransferBlockMixin 이 막았다.
    public static void onTransferBlocked() {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.transfer_blocked")));
    }
    //?}
}
