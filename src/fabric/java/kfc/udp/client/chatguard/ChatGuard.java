package kfc.udp.client.chatguard;

import java.util.UUID;
import kfc.udp.client.moderation.McGame;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.core.chatguard.ChatGate;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.moderation.ReportClient;
import kfc.udp.core.room.HostRoom;
//? if >=26.1 {
/*import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.network.ServerPlayerEntity;
//?}

/** 채팅 믹스인의 입구 — 판단은 core 의 {@link ChatGate}, 여기는 게임 객체를 {@link McGame} 으로 감싸 넘긴다. */
public final class ChatGuard {

    private ChatGuard() {}

    // 방장에게 "전달하지 않았다"를 알릴 때 쓸 서버(방장 본인 화면).
    private static volatile net.minecraft.server.MinecraftServer server;

    public static void noteServer(net.minecraft.server.MinecraftServer s) {
        server = s;
    }

    public static void forget(UUID id) {
        ChatGate.forget(id);
    }

    //? if >=26.1 {
    /*private static ChatGate gate(McGame game, ServerPlayer p) {
    *///?} else {
    private static ChatGate gate(McGame game, ServerPlayerEntity p) {
    //?}
        return new ChatGate(game, new ChatGate.Room() {
            @Override public boolean roomActive() { return HostRoom.isRoomActive(); }
            @Override public boolean publicRoom() { return HostRoom.isActivePublicRoom(); }
            @Override public UUID hostUuid() { return game.hostUuid(); }
            @Override public void tellHost(String key, String fallback, String name) { P2PBanManager.tellHostFb(server, key, fallback, name); }
            @Override public void reportShield(GamePlayer who, Object message) { ReportClient.submitShield(who.id(), message, p.getGameProfile()); }
        });
    }

    //? if >=26.1 {
    /*public static boolean onPacket(ServerPlayer p) {
        McGame game = new McGame().bind(server);
        return gate(game, p).onPacket(game.wrap(p));
    }

    public static boolean allowCommand(ServerPlayer p, String command) {
        McGame game = new McGame().bind(server);
        return gate(game, p).allowCommand(game.wrap(p), command);
    }

    public static boolean allowChat(ServerPlayer p, String text, Object message) {
        McGame game = new McGame().bind(server);
        return gate(game, p).allowChat(game.wrap(p), text, message);
    }
    *///?} else {
    public static boolean onPacket(ServerPlayerEntity p) {
        McGame game = new McGame().bind(server);
        return gate(game, p).onPacket(game.wrap(p));
    }

    public static boolean allowCommand(ServerPlayerEntity p, String command) {
        McGame game = new McGame().bind(server);
        return gate(game, p).allowCommand(game.wrap(p), command);
    }

    public static boolean allowChat(ServerPlayerEntity p, String text, Object message) {
        McGame game = new McGame().bind(server);
        return gate(game, p).allowChat(game.wrap(p), text, message);
    }
    //?}
}
