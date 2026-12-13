// NeoForge 호환 계층 — 클라이언트 쪽 이벤트(틱·접속·채팅·화면·클라이언트 명령). 전용 서버에서는 설치하지 않는다.
package kfc.udp.neoforge;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.time.Instant;
import java.util.UUID;

final class ClientBridge {
    private ClientBridge() {}

    static void install() {
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(ClientBridge::onTick);
        bus.addListener(ClientBridge::onLoggingIn);
        bus.addListener(ClientBridge::onLoggingOut);
        bus.addListener(EventPriority.HIGH, ClientBridge::onChatAllow);
        bus.addListener(EventPriority.LOWEST, ClientBridge::onChat);
        bus.addListener(ClientBridge::onScreenInit);
        bus.addListener(ClientBridge::onScreenRender);
        bus.addListener(ClientBridge::onClientCommands);
    }

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        for (var l : ClientTickEvents.END_CLIENT_TICK.listeners) l.onEndTick(mc);
    }

    private static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn e) {
        Minecraft mc = Minecraft.getInstance();
        Net.log("[net] 클라 접속 이벤트 — JOIN 수신자 {}개", ClientPlayConnectionEvents.JOIN.listeners.size());
        for (var l : ClientPlayConnectionEvents.JOIN.listeners) l.onPlayReady(e.getPlayer().connection, null, mc);
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        Minecraft mc = Minecraft.getInstance();
        for (var l : ClientPlayConnectionEvents.DISCONNECT.listeners) l.onPlayDisconnect(mc.getConnection(), mc);
    }

    private static GameProfile profileOf(UUID id) {
        var conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn == null || id == null ? null : conn.getPlayerInfo(id);
        return info == null ? null : info.getProfile();
    }

    // 받기 전 거름(Fabric 의 ALLOW_CHAT) — 하나라도 거르면 이 줄은 안 보인다
    private static void onChatAllow(ClientChatReceivedEvent e) {
        if (!(e instanceof ClientChatReceivedEvent.Player p)) return;
        GameProfile sender = profileOf(p.getSender());
        for (var l : ClientReceiveMessageEvents.ALLOW_CHAT.listeners) {
            if (!l.allowReceiveChatMessage(p.getMessage(), p.getPlayerChatMessage(), sender, p.getBoundChatType(), Instant.now())) {
                e.setCanceled(true);
                return;
            }
        }
    }

    // 실제로 보이게 된 줄(취소되지 않은 것만) — 플레이어 채팅은 CHAT, 시스템·액션바는 GAME
    private static void onChat(ClientChatReceivedEvent e) {
        if (e instanceof ClientChatReceivedEvent.Player p) {
            GameProfile sender = profileOf(p.getSender());
            for (var l : ClientReceiveMessageEvents.CHAT.listeners)
                l.onReceiveChatMessage(p.getMessage(), p.getPlayerChatMessage(), sender, p.getBoundChatType(), Instant.now());
        } else if (e instanceof ClientChatReceivedEvent.System s) {
            for (var l : ClientReceiveMessageEvents.GAME.listeners) l.onReceiveGameMessage(s.getMessage(), s.isOverlay());
        }
    }

    private static void onScreenInit(ScreenEvent.Init.Post e) {
        var screen = e.getScreen();
        for (var l : ScreenEvents.AFTER_INIT.listeners) l.afterInit(Minecraft.getInstance(), screen, screen.width, screen.height);
    }

    private static void onScreenRender(ScreenEvent.Render.Post e) {
        var ev = ScreenEvents.existingAfterExtract(e.getScreen());
        if (ev == null) return;
        //? if >=26.4 {
        /*for (var l : ev.listeners) l.afterExtract(e.getScreen(), e.getGuiGraphics()); // 26.4: 마우스 위치는 그리기 도구가 갖고 있다
        *///?} elif >=26.1 {
        /*for (var l : ev.listeners) l.afterExtract(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick());
        *///?} else {
        for (var l : ev.listeners) l.afterRender(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick());
        //?}
    }

    // Fabric 쪽 명령 트리에 단 것을 NeoForge 의 클라이언트 명령 트리로 옮긴다 — 소스(FabricClientCommandSource)를 쓰지 않는 명령만 지원한다
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onClientCommands(RegisterClientCommandsEvent e) {
        CommandDispatcher<FabricClientCommandSource> tmp = new CommandDispatcher<>();
        for (var l : ClientCommandRegistrationCallback.EVENT.listeners) l.register(tmp, e.getBuildContext());
        for (CommandNode child : tmp.getRoot().getChildren()) e.getDispatcher().getRoot().addChild(child);
    }
}
