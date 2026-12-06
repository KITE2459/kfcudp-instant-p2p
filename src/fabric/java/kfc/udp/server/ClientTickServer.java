package kfc.udp.server;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import kfc.udp.core.room.ClientTickHost;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
//? if >=26.1 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
//?}

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 클라이언트 틱 따라가기의 서버 쪽 — LAN 방(방장의 통합 서버)과 전용 서버가 같이 쓴다. {@code /p2p clienttick follow|vanilla}(권한 2,
 * 데이터팩 함수 가능), 실제 틱은 점수판 {@code p2p.ctick}. 접속자 쪽은 client.room.ClientTickSync, 판단은 core(ClientTickHost).
 * 패킷 모양은 Paper 플러그인(ClientTick)과 같아야 한다: 켜짐 = boolean 1바이트, 보고 = varint.
 */
public final class ClientTickServer {
    private static final String OBJECTIVE = "p2p.ctick";
    private static final ClientTickHost HOST = new ClientTickHost();

    private ClientTickServer() {}

    //? if >=26.1 {
    /*public record State(boolean follow) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("instant-p2p", "client_tick"));
        static final StreamCodec<FriendlyByteBuf, State> CODEC = CustomPacketPayload.codec((v, buf) -> buf.writeBoolean(v.follow), buf -> new State(buf.readBoolean()));

        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    public record Report(int tps) implements CustomPacketPayload {
        public static final Type<Report> ID = new Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("instant-p2p", "client_tick_report"));
        static final StreamCodec<FriendlyByteBuf, Report> CODEC = CustomPacketPayload.codec((v, buf) -> buf.writeVarInt(v.tps), buf -> new Report(buf.readVarInt()));

        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }
    *///?} else {
    public record State(boolean follow) implements CustomPayload {
        public static final Id<State> ID = new Id<>(net.minecraft.util.Identifier.of("instant-p2p", "client_tick"));
        static final PacketCodec<PacketByteBuf, State> CODEC = CustomPayload.codecOf((v, buf) -> buf.writeBoolean(v.follow), buf -> new State(buf.readBoolean()));

        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record Report(int tps) implements CustomPayload {
        public static final Id<Report> ID = new Id<>(net.minecraft.util.Identifier.of("instant-p2p", "client_tick_report"));
        static final PacketCodec<PacketByteBuf, Report> CODEC = CustomPayload.codecOf((v, buf) -> buf.writeVarInt(v.tps), buf -> new Report(buf.readVarInt()));

        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }
    //?}

    /** 클라이언트·전용 서버 진입점이 한 번 부른다. */
    public static void register() {
        //? if >=26.1 {
        /*PayloadTypeRegistry.clientboundPlay().register(State.ID, State.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Report.ID, Report.CODEC);
        *///?} else {
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
        PayloadTypeRegistry.playC2S().register(Report.ID, Report.CODEC);
        //?}
        ServerPlayNetworking.registerGlobalReceiver(Report.ID, (payload, context) -> HOST.report(id(context.player()), payload.tps()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> HOST.left(id(handler.player)));
        ServerTickEvents.END_SERVER_TICK.register(server -> HOST.tick(System.currentTimeMillis(), () -> online(server), out(server)));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> HOST.reset());
    }

    private static void apply(MinecraftServer server, boolean on) {
        if (on) run(server, "scoreboard objectives add " + OBJECTIVE + " dummy"); // 이미 있으면 조용히 실패한다
        HOST.set(on, online(server), System.currentTimeMillis(), out(server));
    }

    private static ClientTickHost.Out out(MinecraftServer server) {
        return new ClientTickHost.Out() {
            @Override public void send(UUID id, boolean follow) {
                //? if >=26.1 {
                /*ServerPlayer player = server.getPlayerList().getPlayer(id);
                *///?} else {
                ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
                //?}
                if (player != null && ServerPlayNetworking.canSend(player, State.ID)) ServerPlayNetworking.send(player, new State(follow));
            }

            @Override public void score(String name, int tps) { // 점수 API 가 버전마다 달라 명령으로
                run(server, "scoreboard players set " + name + " " + OBJECTIVE + " " + tps);
            }
        };
    }

    // 조용히 실행한다 — executeWithPrefix 는 1.21.10 에서 사라졌다
    private static void run(MinecraftServer server, String command) {
        //? if >=26.1 {
        /*server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        *///?} else {
        var manager = server.getCommandManager();
        manager.execute(manager.getDispatcher().parse(command, server.getCommandSource().withSilent()), command);
        //?}
    }

    //? if >=26.1 {
    /*private static Map<UUID, String> online(MinecraftServer server) {
        Map<UUID, String> out = new LinkedHashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) out.put(p.getUUID(), p.getScoreboardName());
        return out;
    }

    private static UUID id(ServerPlayer player) {
        return player.getUUID();
    }

    // {@code clienttick follow|vanilla} — 부르는 쪽이 {@code p2p} 아래에 단다.
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("clienttick")
                .then(Commands.literal("follow").executes(c -> set(c.getSource(), true)))
                .then(Commands.literal("vanilla").executes(c -> set(c.getSource(), false)));
    }

    private static int set(CommandSourceStack source, boolean on) {
        apply(source.getServer(), on);
        source.sendSuccess(() -> on ? Component.translatableWithFallback("instant-p2p.msg.clienttick_follow", "Client tick now follows the server tick rate.")
                : Component.translatableWithFallback("instant-p2p.msg.clienttick_vanilla", "Client tick is vanilla again."), false);
        return 1;
    }
    *///?} else {
    private static Map<UUID, String> online(MinecraftServer server) {
        Map<UUID, String> out = new LinkedHashMap<>();
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) out.put(p.getUuid(), p.getNameForScoreboard());
        return out;
    }

    private static UUID id(ServerPlayerEntity player) {
        return player.getUuid();
    }

    /** {@code clienttick follow|vanilla} — 부르는 쪽이 {@code p2p} 아래에 단다. */
    public static LiteralArgumentBuilder<ServerCommandSource> command() {
        return CommandManager.literal("clienttick")
                .then(CommandManager.literal("follow").executes(c -> set(c.getSource(), true)))
                .then(CommandManager.literal("vanilla").executes(c -> set(c.getSource(), false)));
    }

    private static int set(ServerCommandSource source, boolean on) {
        apply(source.getServer(), on);
        source.sendFeedback(() -> on ? Text.translatableWithFallback("instant-p2p.msg.clienttick_follow", "Client tick now follows the server tick rate.")
                : Text.translatableWithFallback("instant-p2p.msg.clienttick_vanilla", "Client tick is vanilla again."), false);
        return 1;
    }
    //?}
}
