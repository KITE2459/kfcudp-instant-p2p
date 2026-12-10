package kfc.udp.client.room;

import kfc.udp.client.*;
import kfc.udp.client.room.*;
import kfc.udp.client.gui.room.PauseMenu;
import kfc.udp.core.room.HostRoom;
import kfc.udp.core.room.HostNotices;
import static kfc.udp.client.room.McClient.*;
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
/** 초대 코드로 방에 들어가기. */
public final class RoomJoin {

    private RoomJoin() {}

    /** 방 클릭 → 입장 전 확인(RoomMembersProbe)이 도는 중 — 연타로 접속이 두 번 시작되지 않게(클라이언트 스레드 전용). */
    private static boolean joinCheckInFlight = false;
    /**
     * RoomListScreen 하단 코드 입력·방 목록 클릭·빠른 시작 공용 — 코드로 접속.
     * <p>
     * 접속을 시작하기 전에 방에 내가 차단한 유저가 있는지 먼저 확인한다(RoomMembersProbe, 네트워크라 별도 스레드).
     * 있으면 네/아니오 창을 띄워 "네"일 때만 접속하고, "아니오"면 누른 화면(방 목록)으로 돌아간다.
     */
    //? if >=26.1 {
    /*public static void joinRoomByCode(Minecraft client, Screen parent, String code) {
    *///?} else {
    public static void joinRoomByCode(MinecraftClient client, Screen parent, String code) {
    //?}
        joinRoomByCode(client, parent, code, null);
    }

    /** {@code roomVersion} = 방 목록이 아는 그 방의 마인크래프트 버전(모르면 null) — ViaFabricPlus 가 있으면 이번 접속의 대상 버전이 된다. */
    //? if >=26.1 {
    /*public static void joinRoomByCode(Minecraft client, Screen parent, String code, String roomVersion) {
    *///?} else {
    public static void joinRoomByCode(MinecraftClient client, Screen parent, String code, String roomVersion) {
    //?}
        if (joinCheckInFlight) return;
        joinCheckInFlight = true;
        Screen current = kfcudp$currentScreen(client);
        Thread t = new Thread(() -> {
            java.util.List<String> blocked = kfc.udp.core.room.RoomMembersProbe.blockedPlayerNames(code);
            client.execute(() -> {
                joinCheckInFlight = false;
                if (kfcudp$currentScreen(client) != current) return; // 확인하는 사이 화면을 벗어났으면 접속하지 않는다
                // 차단한 유저가 있으면 방 목록 화면 위에 팝업으로 묻는다 — "아니오"(또는 10초 경과)면 그 화면 그대로.
                if (!blocked.isEmpty() && current instanceof RoomListScreen roomList) {
                    roomList.confirmBlockedJoin(blocked, () -> connectToRoom(client, parent, code, roomVersion));
                    return;
                }
                connectToRoom(client, parent, code, roomVersion);
            });
        }, "instant-p2p-join-check");
        t.setDaemon(true);
        t.start();
    }

    // 주소/서버정보 타입과 접속 진입점 이름이 통째로 달라(ServerData/ServerInfo,
    // startConnecting/connect) 여기만 에라별 본문을 따로 둔다.
    //? if >=26.1 {
    /*private static void connectToRoom(Minecraft client, Screen parent, String code, String roomVersion) {
        ViaBridge.target(roomVersion);
        String address = "quic." + code;
        ServerAddress serverAddress = ServerAddress.parseString(address);
        ServerData serverInfo = new ServerData(
                Component.translatable("instant-p2p.join_room.server_name").getString(), address, ServerData.Type.OTHER);
        ConnectScreen.startConnecting(parent, client, serverAddress, serverInfo, false, null);
    }
    *///?} else {
    private static void connectToRoom(MinecraftClient client, Screen parent, String code, String roomVersion) {
        ViaBridge.target(roomVersion);
        String address = "quic." + code;
        ServerAddress serverAddress = ServerAddress.parse(address);
        ServerInfo serverInfo = new ServerInfo(
                Text.translatable("instant-p2p.join_room.server_name").getString(), address, ServerInfo.ServerType.OTHER);
        ConnectScreen.connect(parent, client, serverAddress, serverInfo, false, null);
    }
    //?}
}
