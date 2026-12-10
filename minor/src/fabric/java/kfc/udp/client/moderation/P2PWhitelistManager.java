package kfc.udp.client.moderation;

import kfc.udp.core.util.JsonFiles;

import com.google.gson.*;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.MinecraftServer;
//? if >=26.1 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
//?}
import static kfc.udp.core.moderation.WhiteList.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

//? if >=26.1 {
/*import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
*///?} else {
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;
//?}

/**
 * 바닐라 화이트리스트(whitelist on/off/add/remove/list)를 그대로 옮겨온 것.
 * {@code add}는 {@link P2PBanManager#lookupProfile}로 접속 이력 없는 플레이어도
 * Mojang API/usercache.json 캐시를 통해 이름만으로 찾는다(바닐라와 동일).
 * <p>
 * 방장은 {@link P2PBanManager#checkCanJoin}에서 이미 모든 체크보다 먼저 통과되므로
 * 화이트리스트가 켜져 있어도 항상 들어올 수 있다.
 */
public class P2PWhitelistManager {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-whitelist");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();


    // -------------------------------------------------------------------------
    // 자동완성 제공자
    // -------------------------------------------------------------------------

    //? if >=26.1 {
    /*
    //? if >=26.4 {
    /^private static final SuggestionProvider<CommandSourceStack> ONLINE_PLAYERS =
            net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, ctx, builder) -> {
                P2PBanManager.commands(server).whitelistCandidates().forEach(builder::suggest);
                return builder.buildFuture();
            });

    private static final SuggestionProvider<CommandSourceStack> WHITELISTED_PLAYER_NAMES =
            net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, ctx, builder) -> {
                for (JsonObject o : whitelist.values()) {
                    if (o.has("name")) builder.suggest(o.get("name").getAsString());
                }
                return builder.buildFuture();
            });
    ^///?} else {
    private static final SuggestionProvider<CommandSourceStack> ONLINE_PLAYERS =
            (ctx, builder) -> {
                P2PBanManager.commands(ctx.getSource().getServer()).whitelistCandidates().forEach(builder::suggest);
                return builder.buildFuture();
            };

    private static final SuggestionProvider<CommandSourceStack> WHITELISTED_PLAYER_NAMES =
            (ctx, builder) -> {
                for (JsonObject o : whitelist.values()) {
                    if (o.has("name")) builder.suggest(o.get("name").getAsString());
                }
                return builder.buildFuture();
            };
    //?}
    *///?} else {
    private static final SuggestionProvider<ServerCommandSource> ONLINE_PLAYERS =
            (ctx, builder) -> {
                P2PBanManager.commands(ctx.getSource().getServer()).whitelistCandidates().forEach(builder::suggest);
                return builder.buildFuture();
            };

    private static final SuggestionProvider<ServerCommandSource> WHITELISTED_PLAYER_NAMES =
            (ctx, builder) -> {
                for (JsonObject o : whitelist.values()) {
                    if (o.has("name")) builder.suggest(o.get("name").getAsString());
                }
                return builder.buildFuture();
            };
    //?}

    // -------------------------------------------------------------------------
    // 커맨드 등록
    // -------------------------------------------------------------------------

    /** openToLan 후 커맨드 매니저 재초기화로 날아간 명령어 재등록 */
    public static void reregisterToDispatcher(MinecraftServer server) {
        //? if >=26.4 {
        /*// 26.4 의 명령 관리자는 디스패처를 내놓지 않는다 — 등록 콜백이 이미 넣었다.
        *///?} else if >=26.1 {
        /*registerCommands(server.getCommands().getDispatcher());
        *///?} else {
        registerCommands(server.getCommandManager().getDispatcher());
        //?}
    }

    public static void registerCommands() {
        load();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                registerCommands(dispatcher));
    }

    //? if >=26.1 {
    /*private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
    *///?} else {
    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
    //?}
        dispatcher.register(literal("whitelist")
                .requires(kfc.udp.server.Perm.of(P2PBanManager.requireAdminOrHost()))
                .then(literal("on").executes(ctx -> executeSetEnabled(ctx.getSource(), true)))
                .then(literal("off").executes(ctx -> executeSetEnabled(ctx.getSource(), false)))
                .then(literal("list").executes(ctx -> executeList(ctx.getSource())))
                .then(literal("add")
                        .then(argument("player", kfc.udp.server.Args.word())
                                .suggests(ONLINE_PLAYERS)
                                .executes(ctx -> executeAdd(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player")))))
                .then(literal("remove")
                        .then(argument("player", kfc.udp.server.Args.word())
                                .suggests(WHITELISTED_PLAYER_NAMES)
                                .executes(ctx -> executeRemove(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player"))))));

        // "whitelist"도 바닐라가 등록하는 이름이라 위 .requires()가 addChild() 병합
        // 과정에서 조용히 버려질 수 있다 — 실제로 트리에 남은 노드를 찾아 강제로
        // 덮어쓴다. P2PBanManager.forceRequirement / CommandNodes 주석 참고.
        CommandNodes.setRequirement(dispatcher.getRoot().getChild("whitelist"), kfc.udp.server.Perm.of(P2PBanManager.requireAdminOrHost()));
    }

    // -------------------------------------------------------------------------
    // 커맨드 실행
    // -------------------------------------------------------------------------

    //? if >=26.1 {
    /*private static int executeSetEnabled(CommandSourceStack src, boolean value) {
        return P2PBanManager.commands(src.getServer()).whitelistEnabled(P2PBanManager.reply(src), value);
    }

    private static int executeList(CommandSourceStack src) {
        return P2PBanManager.commands(src.getServer()).whitelistList(P2PBanManager.reply(src));
    }

    private static int executeAdd(CommandSourceStack src, String name) {
        return P2PBanManager.commands(src.getServer()).whitelistAdd(P2PBanManager.reply(src), name);
    }

    private static int executeRemove(CommandSourceStack src, String name) {
        return P2PBanManager.commands(src.getServer()).whitelistRemove(P2PBanManager.reply(src), name);
    }
    *///?} else {
    private static int executeSetEnabled(ServerCommandSource src, boolean value) {
        return P2PBanManager.commands(src.getServer()).whitelistEnabled(P2PBanManager.reply(src), value);
    }

    private static int executeList(ServerCommandSource src) {
        return P2PBanManager.commands(src.getServer()).whitelistList(P2PBanManager.reply(src));
    }

    private static int executeAdd(ServerCommandSource src, String name) {
        return P2PBanManager.commands(src.getServer()).whitelistAdd(P2PBanManager.reply(src), name);
    }

    private static int executeRemove(ServerCommandSource src, String name) {
        return P2PBanManager.commands(src.getServer()).whitelistRemove(P2PBanManager.reply(src), name);
    }
    //?}
}
