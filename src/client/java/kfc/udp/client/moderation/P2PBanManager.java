package kfc.udp.client.moderation;
import kfc.udp.core.moderation.ExpelList;
import kfc.udp.core.moderation.OpList;
import kfc.udp.core.moderation.AdmitList;
import kfc.udp.core.moderation.WhiteList;

import kfc.udp.core.room.PublicRoomAnnouncer;
import kfc.udp.core.room.RoomMembersProbe;
import kfc.udp.client.room.RoomRoles;
import kfc.udp.core.util.JsonFiles;

import kfc.udp.core.quic.QuicBridge;
import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.MinecraftServer;
import com.mojang.brigadier.CommandDispatcher;
//? if >=26.1 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
*///?} else {
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
//? if >=1.21.9
//import net.minecraft.server.PlayerConfigEntry;
//?}
import static kfc.udp.core.moderation.BanList.*;
import kfc.udp.core.moderation.BanList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.*;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

//? if >=26.1 {
/*import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
*///?} else {
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;
//?}

/**
 * 서버(호스팅 중인 방)의 밴/킥 명령어 + 로그인 단계 거부(checkCanJoin)를 담당하는
 * 동시에, 방 목록 화면(RoomListScreen)의 "개인 차단" 아이콘도 여기 하나로 합쳐서
 * 처리한다 — 예전엔 별도 클래스(P2PBlockManager)가 자기만의 파일(blocked-players.json)을
 * 따로 관리했는데, 인게임에서 밴한 사람은 방 목록에서도 안 보여야 하고 방 목록에서
 * 차단한 사람은 내 방에 못 들어와야 한다는 요구를 "동기화"로 풀면 두 파일이 어긋날
 * 여지가 늘 남는다 — 그래서 애초에 같은 맵/같은 파일({@link #bannedPlayers},
 * banned-players.json) 하나만 두고 양쪽이 그걸 그대로 참조하게 했다.
 * <p>
 * <b>양방향 차단이 되는 원리</b> — 필터링은 전부 조회하는 쪽(클라이언트) 로컬에서만
 * 일어난다(서버가 대상을 가려서 안 보내주는 게 아니다):
 * <ul>
 *   <li>"내가 밴/차단한 사람 방이 안 보임" — 내 화면이 방 목록을 받은 뒤, 방장의
 *       hostUuid가 {@link #isPlayerBanned}면 그 방을 그냥 숨긴다.</li>
 *   <li>"밴/차단한 사람한테 내 방이 안 보임" — 내가 방을 공개할 때 내 밴 목록을
 *       해시로 바꿔 방 공지 payload에 같이 실어 보낸다({@link #encodeBannedPlayerHashes},
 *       PublicRoomAnnouncer 참고). 그 목록을 받아보는 모든 클라이언트가 "내 UUID가
 *       이 방의 밴 목록에 있나"를 {@link #isBannedIn}으로 확인해서, 있으면 자기
 *       화면에서 그 방을 숨긴다.</li>
 * </ul>
 * 후자는 서버가 강제하는 게 아니라 각 클라이언트가 스스로 지키는 방식이라 완벽한
 * 보안 경계는 아니지만(악의적으로 이 모드를 고쳐 쓰면 무시할 수 있음), "서로 안
 * 보고 싶다"는 사회적 기능 목적에는 충분하다. IP 밴({@link #bannedIps})은 이
 * 통합 대상이 아니다 — 방 목록 차단은 어디까지나 UUID(플레이어) 단위 취향이고,
 * IP 밴은 더 강한 별도의 수동 조치로 남겨둔다.
 */
public class P2PBanManager {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-ban");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ISO_INSTANT;


    // -------------------------------------------------------------------------
    // 버전 호환 헬퍼 — 1.21.9에서 GameProfile/isHost/권한 체크 API가 바뀜
    // -------------------------------------------------------------------------

    /** {@code GameProfile#getId()} → {@code id()} (1.21.9+, record화) */
    public static UUID profileId(GameProfile profile) {
        //? if >=1.21.9 {
        /*return profile.id();
        *///?} else {
        return profile.getId();
        //?}
    }

    /** {@code GameProfile#getName()} → {@code name()} (1.21.9+, record화) */
    public static String profileName(GameProfile profile) {
        //? if >=1.21.9 {
        /*return profile.name();
        *///?} else {
        return profile.getName();
        //?}
    }

    // 아래 6개는 Yarn/Mojang에서 이름만 다른 서버 API를 한 줄씩 감싼 것 — 이게 있어야
    // checkCanJoin과 명령어 실행부(executeBan 등)를 에라별로 복붙하지 않고 한 벌만 둘 수 있다
    // (본문은 공용, 시그니처 줄만 분기 — registerBanCommands와 같은 방식).

    /** 채팅 컴포넌트 생성 — Text(Yarn)/Component(Mojang). 브리가디어 {@code literal}과 이름이 겹쳐 msg로 둔다.
     * KfcudpClient도 같은 이유로 이걸 쓴다(에라별 본문 복붙을 피하려면 이 한 줄이 필요하다). */
    //? if >=26.1 {
    /*public static Component msg(String text) {
        return Component.literal(text);
    }

    public static Component msgKey(String key, Object... args) {
        return Component.translatable(key, args);
    }

    // 번역 키 + 영어 대체 문구 — 이 모드의 번역이 없는 클라이언트(바닐라 LAN 접속자 등)에도 키 이름 대신 읽을 수 있는 문장이 간다.
    public static Component msgFb(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("instant-p2p." + key, fallback, args);
    }

    // 명령 실행자에게 피드백 한 줄 — sendFeedback → sendSuccess 개명(26.1).
    private static void feedback(CommandSourceStack src, String text) {
        src.sendSuccess(() -> msg(text), false);
    }

    private static void feedbackFb(CommandSourceStack src, String key, String fallback, Object... args) {
        src.sendSuccess(() -> msgFb(key, fallback, args), false);
    }

    // LAN(방)이 열려 있는지 — isRemote → isPublished 개명(26.1).
    private static boolean isHosting(MinecraftServer server) {
        return server.isPublished();
    }

    private static List<ServerPlayer> onlinePlayers(MinecraftServer server) {
        return server.getPlayerList().getPlayers();
    }

    private static ServerPlayer playerByUuid(MinecraftServer server, UUID id) {
        return server.getPlayerList().getPlayer(id);
    }

    private static ServerPlayer playerByName(MinecraftServer server, String name) {
        return server.getPlayerList().getPlayerByName(name);
    }

    private static void disconnect(ServerPlayer player, String reason) {
        player.connection.disconnect(msg(reason));
    }

    private static void disconnectFb(ServerPlayer player, String key, String fallback, Object... args) {
        player.connection.disconnect(msgFb(key, fallback, args));
    }

    // 다른 클래스(채팅 도배 킥 등)가 쓰는 킥 — 이 모드의 번역 키로 안내한다.
    public static void kickFb(ServerPlayer player, String key, String fallback, Object... args) {
        disconnectFb(player, key, fallback, args);
    }

    // 화면 위쪽 한 줄 안내(채팅창에 쌓지 않는다).
    public static void overlayFb(ServerPlayer player, String key, String fallback, Object... args) {
        player.sendSystemMessage(msgFb(key, fallback, args), true);
    }

    // 이름으로 찾은 접속자에게 안내하거나 내보낸다 / 서버 콘솔 권한으로 명령 실행(게임 모드·텔레포트 — 버전마다 다른 API 를 피한다).
    public static void overlayByName(MinecraftServer server, String name, String key, String fallback) {
        ServerPlayer p = playerByName(server, name);
        if (p != null) overlayFb(p, key, fallback);
    }

    public static void kickByName(MinecraftServer server, String name, String key, String fallback) {
        ServerPlayer p = playerByName(server, name);
        if (p != null) disconnectFb(p, key, fallback);
    }

    public static void runServerCommand(MinecraftServer server, String command) {
        // 조용히 — 이 명령들(gamemode·tp)의 "[Server: …]" 결과가 방장 채팅에 뜨지 않게 한다
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    // 방장(내 PC)에게만 채팅 한 줄 — 보호 규칙이 무엇을 막았는지 조용히 알릴 때 쓴다.
    public static void tellHostFb(MinecraftServer server, String key, String fallback, Object... args) {
        if (server == null) return;
        ServerPlayer host = server.getPlayerList().getPlayer(kfc.udp.client.KfcudpClient.currentHostUuid());
        if (host != null) host.sendSystemMessage(msgFb(key, fallback, args));
    }
    *///?} else {
    public static Text msg(String text) {
        return Text.literal(text);
    }

    public static Text msgKey(String key, Object... args) {
        return Text.translatable(key, args);
    }

    // 번역 키 + 영어 대체 문구 — 이 모드의 번역이 없는 클라이언트(바닐라 LAN 접속자 등)에도 키 이름 대신 읽을 수 있는 문장이 간다.
    public static Text msgFb(String key, String fallback, Object... args) {
        return Text.translatableWithFallback("instant-p2p." + key, fallback, args);
    }

    /** 명령 실행자에게 피드백 한 줄 — sendFeedback → sendSuccess 개명(26.1). */
    private static void feedback(ServerCommandSource src, String text) {
        src.sendFeedback(() -> msg(text), false);
    }

    private static void feedbackFb(ServerCommandSource src, String key, String fallback, Object... args) {
        src.sendFeedback(() -> msgFb(key, fallback, args), false);
    }

    /** LAN(방)이 열려 있는지 — isRemote → isPublished 개명(26.1). */
    private static boolean isHosting(MinecraftServer server) {
        return server.isRemote();
    }

    private static List<ServerPlayerEntity> onlinePlayers(MinecraftServer server) {
        return server.getPlayerManager().getPlayerList();
    }

    private static ServerPlayerEntity playerByUuid(MinecraftServer server, UUID id) {
        return server.getPlayerManager().getPlayer(id);
    }

    private static ServerPlayerEntity playerByName(MinecraftServer server, String name) {
        return server.getPlayerManager().getPlayer(name);
    }

    private static void disconnect(ServerPlayerEntity player, String reason) {
        player.networkHandler.disconnect(msg(reason));
    }

    private static void disconnectFb(ServerPlayerEntity player, String key, String fallback, Object... args) {
        player.networkHandler.disconnect(msgFb(key, fallback, args));
    }

    /** 다른 클래스(채팅 도배 킥 등)가 쓰는 킥 — 이 모드의 번역 키로 안내한다. */
    public static void kickFb(ServerPlayerEntity player, String key, String fallback, Object... args) {
        disconnectFb(player, key, fallback, args);
    }

    /** 화면 위쪽 한 줄 안내(채팅창에 쌓지 않는다). */
    public static void overlayFb(ServerPlayerEntity player, String key, String fallback, Object... args) {
        player.sendMessage(msgFb(key, fallback, args), true);
    }

    /** 이름으로 찾은 접속자에게 안내하거나 내보낸다 / 서버 콘솔 권한으로 명령 실행(게임 모드·텔레포트 — 버전마다 다른 API 를 피한다). */
    public static void overlayByName(MinecraftServer server, String name, String key, String fallback) {
        ServerPlayerEntity p = playerByName(server, name);
        if (p != null) overlayFb(p, key, fallback);
    }

    public static void kickByName(MinecraftServer server, String name, String key, String fallback) {
        ServerPlayerEntity p = playerByName(server, name);
        if (p != null) disconnectFb(p, key, fallback);
    }

    public static void runServerCommand(MinecraftServer server, String command) {
        // executeWithPrefix 는 1.21.10 에서 사라졌다 — 파싱 후 실행하는 길은 모든 버전에 있다.
        var manager = server.getCommandManager();
        manager.execute(manager.getDispatcher().parse(command, server.getCommandSource().withSilent()), command); // 조용히 — "[Server: …]" 결과가 방장 채팅에 뜨지 않게
    }

    /** 방장(내 PC)에게만 채팅 한 줄 — 보호 규칙이 무엇을 막았는지 조용히 알릴 때 쓴다. */
    public static void tellHostFb(MinecraftServer server, String key, String fallback, Object... args) {
        if (server == null) return;
        ServerPlayerEntity host = server.getPlayerManager().getPlayer(kfc.udp.client.KfcudpClient.currentHostUuid());
        if (host != null) host.sendMessage(msgFb(key, fallback, args));
    }
    //?}

    /** {@code MinecraftServer#isHost(GameProfile)} → {@code isHost(PlayerConfigEntry)} (1.21.9+) */
    private static boolean isHost(MinecraftServer server, GameProfile profile) {
        if (profile == null) return false;
        //? if >=26.1 {
        /*return server.isSingleplayerOwner(new NameAndId(profile));
        *///?}
        //? if >=1.21.9 <26.1 {
        /*return server.isHost(new PlayerConfigEntry(profile));
        *///?}
        //? if <1.21.9 {
        return server.isHost(profile);
        //?}
    }

    /** OP 목록에 올라 있는지(방장이 /op로 준 것) — "명령어 허용"(치트) 설정과 무관하다.
     * OP 목록 조회 API가 1.21.9(PlayerConfigEntry)·26.1(getOps/NameAndId)에서 바뀌었다. */
    private static boolean isOp(MinecraftServer server, GameProfile profile) {
        if (profile == null) return false;
        //? if >=26.1 {
        /*return server.getPlayerList().getOps().get(new NameAndId(profile)) != null;
        *///?}
        //? if >=1.21.9 <26.1 {
        /*return server.getPlayerManager().getOpList().get(new PlayerConfigEntry(profile)) != null;
        *///?}
        //? if <1.21.9 {
        return server.getPlayerManager().getOpList().get(profile) != null;
        //?}
    }

    /** 다른 패키지(예: KfcudpClient)에서 "이 플레이어가 방장인가"를 물을 때 쓰는 공개 버전. */
    //? if >=26.1 {
    /*public static boolean isHost(MinecraftServer server, ServerPlayer player) {
    *///?} else {
    public static boolean isHost(MinecraftServer server, ServerPlayerEntity player) {
    //?}
        return player != null && isHost(server, player.getGameProfile());
    }

    /**
     * kick/ban/pardon/whitelist — 방장이거나, 방장이 /op로 OP를 준 사람만 쓸 수 있다("명령어 허용" 설정과 무관).
     * <p>
     * 바닐라의 {@code hasPermissionLevel}/{@code isOperator} 경로는 쓰지 않고 OP 목록 자체를 본다({@link #isOp}) —
     * {@code PlayerManager.isOperator()}가 {@code ops.contains(entry) || (isHost && areCommandsAllowed) || cheatsAllowed}로
     * 구현돼 있어서, "명령어 허용"(치트)이 켜지면 OP를 안 받은 접속자까지 전부 op 취급되어 누구나 ban을 쓰게 된다.
     */
    //? if >=26.1 {
    /*static Predicate<CommandSourceStack> requireAdminOrHost() {
        return src -> {
            MinecraftServer server = src.getServer();
            return server != null && src.getEntity() instanceof ServerPlayer sp
                    && (isHost(server, sp) || isOp(server, sp.getGameProfile()));
        };
    }
    *///?} else {
    static Predicate<ServerCommandSource> requireAdminOrHost() {
        return src -> {
            MinecraftServer server = src.getServer();
            return server != null && src.getEntity() instanceof ServerPlayerEntity sp
                    && (isHost(server, sp) || isOp(server, sp.getGameProfile()));
        };
    }
    //?}

    /**
     * OP 부여·회수는 방장만 쓸 수 있다 — OP를 받은 사람도 못 쓴다. OP는 치트 명령어에 더해 우리 kick/ban까지 주는 권한이라, OP끼리 서로 줄 수 있으면 방장이 모르는 사이 방 전체 권한이 퍼진다.
     */
    //? if >=26.1 {
    /*static Predicate<CommandSourceStack> requireHost() {
        return src -> {
            MinecraftServer server = src.getServer();
            return server != null && src.getEntity() instanceof ServerPlayer sp && isHost(server, sp);
        };
    }
    *///?} else {
    static Predicate<ServerCommandSource> requireHost() {
        return src -> {
            MinecraftServer server = src.getServer();
            return server != null && src.getEntity() instanceof ServerPlayerEntity sp && isHost(server, sp);
        };
    }
    //?}

    /**
     * 채팅 단추([허용]/[내보내기])로 눌리는 명령용 {@link #requireHost}. 1.21.6+ 는 채팅의 클릭 명령이 "권한 없는 가짜 소스로는 안 보이는" 명령이면
     * (서버가 트리에 restricted 로 표시한다 — 권한 없는 소스로 requirement 를 돌려 본다) 실행 전에 확인 창을 띄운다. 그 가짜 소스는 server 가 null 이라,
     * 여기서만 통과시키고(= 단추가 확인 없이 바로 실행) 진짜 실행에서는 방장만 쓸 수 있다.
     */
    //? if >=26.1 {
    /*static Predicate<CommandSourceStack> requireHostNoConfirm() {
        return src -> {
            MinecraftServer server = src.getServer();
            if (server == null) return true;
            return src.getEntity() instanceof ServerPlayer sp && isHost(server, sp);
        };
    }
    *///?} else {
    static Predicate<ServerCommandSource> requireHostNoConfirm() {
        return src -> {
            MinecraftServer server = src.getServer();
            if (server == null) return true;
            return src.getEntity() instanceof ServerPlayerEntity sp && isHost(server, sp);
        };
    }
    //?}

    /** {@link #lookupProfile}의 결과 — 버전 무관하게 uuid+name만 필요할 때 쓰는 최소 표현. */
    public record ProfileLookup(UUID id, String name) {}

    /**
     * 접속 이력 없는(오프라인) 플레이어도 이름으로 찾는다 — 바닐라
     * {@code GameProfileArgumentType}이 쓰는 것과 동일한 usercache.json 캐시 →
     * Mojang API 경로. 서버 스레드에서 블로킹 호출이라(바닐라도 동일) 커맨드
     * 실행 컨텍스트에서만 불러야 한다.
     * <p>
     * 1.21.9부터 캐시 접근 경로가 {@code getUserCache()} → {@code getApiServices().nameToIdCache()}로,
     * 반환 타입이 {@code GameProfile} → {@code PlayerConfigEntry}로 바뀌었다.
     */
    static ProfileLookup lookupProfile(MinecraftServer server, String name) {
        //? if >=26.1 {
        /*return server.services().nameToIdCache().get(name)
                .map(e -> new ProfileLookup(e.id(), e.name()))
                .orElse(null);
        *///?}
        //? if >=1.21.9 <26.1 {
        /*return server.getApiServices().nameToIdCache().findByName(name)
                .map(e -> new ProfileLookup(e.id(), e.name()))
                .orElse(null);
        *///?}
        //? if <1.21.9 {
        return server.getUserCache().findByName(name)
                .map(p -> new ProfileLookup(profileId(p), profileName(p)))
                .orElse(null);
        //?}
    }

    // P2POpManager 가 쓰는 얇은 공개 통로 — OP 부여·회수·조회 API 가 버전마다 달라 구현은 여기 한 곳에 둔다.
    static boolean isOpProfile(MinecraftServer server, ProfileLookup lookup) {
        return isOp(server, new GameProfile(lookup.id(), lookup.name()));
    }

    static void grantOpPublic(MinecraftServer server, ProfileLookup lookup, int level) {
        grantOpAtLevel(server, lookup, level);
    }

    /**
     * OP 를 <b>지정한 권한 레벨</b>로 올린다. 바닐라 addToOperators/op(...) 는 서버 기본 레벨을 쓰는데 통합 서버의 기본은 2(치트 명령어)다. 그 기본 대신 레벨을 지정해 파일(ops.json)의 값을 따른다(ban·kick 은
     * 우리 명령이 OP 소속으로 판단하므로 레벨과 무관하다). 바닐라 ops.json 항목과 같은 JSON 으로 항목을 만들어 OP 목록에 직접 넣는다(이미 있으면 덮어쓴다) — 에라마다 생성자는 달라도 JsonObject 생성자는 같다.
     */
    private static void grantOpAtLevel(MinecraftServer server, ProfileLookup lookup, int level) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", lookup.id().toString());
        o.addProperty("name", lookup.name());
        o.addProperty("level", level);
        o.addProperty("bypassesPlayerLimit", false);
        //? if >=26.1 {
        /*server.getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(o));
        var sp = server.getPlayerList().getPlayer(lookup.id());
        if (sp != null) server.getPlayerList().sendPlayerPermissionLevel(sp); // 명령어 트리·권한을 바로 갱신
        *///?} else {
        server.getPlayerManager().getOpList().add(new net.minecraft.server.OperatorEntry(o));
        var sp = server.getPlayerManager().getPlayer(lookup.id());
        if (sp != null) server.getPlayerManager().sendCommandTree(sp); // 명령어 트리·권한을 바로 갱신
        //?}
    }

    static void revokeOpPublic(MinecraftServer server, ProfileLookup lookup) {
        revokeOp(server, lookup);
    }

    /** {@code addToOperators(GameProfile)} → {@code addToOperators(PlayerConfigEntry)} (1.21.9+) → {@code PlayerList.op(NameAndId)} (26.1+) */
    private static void grantOp(MinecraftServer server, ProfileLookup lookup) {
        //? if >=26.1 {
        /*server.getPlayerList().op(new NameAndId(lookup.id(), lookup.name()));
        *///?}
        //? if >=1.21.9 <26.1 {
        /*server.getPlayerManager().addToOperators(new PlayerConfigEntry(lookup.id(), lookup.name()));
        *///?}
        //? if <1.21.9 {
        server.getPlayerManager().addToOperators(new GameProfile(lookup.id(), lookup.name()));
        //?}
    }

    private static void revokeOp(MinecraftServer server, ProfileLookup lookup) {
        //? if >=26.1 {
        /*server.getPlayerList().deop(new NameAndId(lookup.id(), lookup.name()));
        *///?}
        //? if >=1.21.9 <26.1 {
        /*server.getPlayerManager().removeFromOperators(new PlayerConfigEntry(lookup.id(), lookup.name()));
        *///?}
        //? if <1.21.9 {
        server.getPlayerManager().removeFromOperators(new GameProfile(lookup.id(), lookup.name()));
        //?}
    }

    // -------------------------------------------------------------------------
    // 자동완성 제공자
    // -------------------------------------------------------------------------

    // 목록을 뽑는 부분은 에라 공용(아래 3개) — 밴 맵 순회는 P2PBanManager.class 락 아래서만
    // 해야 하는데(load/save와 같은 락), 그 synchronized 블록이 에라별로 복붙돼 있으면 한쪽만
    // 고치는 사고가 난다. 자동완성 제공자 자체는 소스 타입이 달라 선언만 분기한다.
    /** 현재 접속 중인 플레이어 이름 */
    private static List<String> onlinePlayerNames(MinecraftServer server) {
        List<String> names = new ArrayList<>();
        for (var sp : onlinePlayers(server)) {
            names.add(profileName(sp.getGameProfile()));
        }
        return names;
    }

    /** /op 후보 — 이미 OP 인 사람과 방장은 뺀다(바닐라 /op 와 같다: 이미 준 사람은 자동완성에 안 뜬다). */
    private static List<String> nonOpOnlineNames(MinecraftServer server) {
        List<String> names = new ArrayList<>();
        for (var sp : onlinePlayers(server)) {
            if (isHost(server, sp.getGameProfile()) || isOp(server, sp.getGameProfile())
                    || OpList.contains(profileId(sp.getGameProfile()).toString())) continue;
            names.add(profileName(sp.getGameProfile()));
        }
        return names;
    }

    /** /ban 후보 — 이미 밴된 사람과 방장은 뺀다(바닐라 /ban 과 같다). */
    private static List<String> unbannedOnlineNames(MinecraftServer server) {
        List<String> names = new ArrayList<>();
        for (var sp : onlinePlayers(server)) {
            if (isHost(server, sp.getGameProfile()) || isPlayerBanned(profileId(sp.getGameProfile()).toString())) continue;
            names.add(profileName(sp.getGameProfile()));
        }
        return names;
    }

    //? if >=26.1 {
    /*private static final SuggestionProvider<CommandSourceStack> ONLINE_PLAYERS =
            (ctx, b) -> SharedSuggestionProvider.suggest(onlinePlayerNames(ctx.getSource().getServer()), b);
    private static final SuggestionProvider<CommandSourceStack> BANNED_PLAYER_NAMES =
            (ctx, b) -> SharedSuggestionProvider.suggest(bannedNames(), b);
    private static final SuggestionProvider<CommandSourceStack> BANNED_IPS_LIST =
            (ctx, b) -> SharedSuggestionProvider.suggest(bannedIpList(), b);
    private static final SuggestionProvider<CommandSourceStack> OP_CANDIDATES =
            (ctx, b) -> SharedSuggestionProvider.suggest(nonOpOnlineNames(ctx.getSource().getServer()), b);
    private static final SuggestionProvider<CommandSourceStack> BAN_CANDIDATES =
            (ctx, b) -> SharedSuggestionProvider.suggest(unbannedOnlineNames(ctx.getSource().getServer()), b);
    // 현재 OP인 플레이어 이름 자동완성 (deop 용)
    private static final SuggestionProvider<CommandSourceStack> PENDING_NAMES =
            (ctx, b) -> SharedSuggestionProvider.suggest(AdmitList.pendingNames(), b);
    private static final SuggestionProvider<CommandSourceStack> ADMITTED_NAMES =
            (ctx, b) -> SharedSuggestionProvider.suggest(AdmitList.trustedNames(), b);
    private static final SuggestionProvider<CommandSourceStack> OP_NAMES =
            (ctx, b) -> {
                java.util.Set<String> all = new java.util.LinkedHashSet<>(java.util.Arrays.asList(ctx.getSource().getServer().getPlayerList().getOpNames()));
                all.addAll(OpList.names());
                return SharedSuggestionProvider.suggest(all, b);
            };
    *///?} else {
    private static final SuggestionProvider<ServerCommandSource> ONLINE_PLAYERS =
            (ctx, b) -> CommandSource.suggestMatching(onlinePlayerNames(ctx.getSource().getServer()), b);
    private static final SuggestionProvider<ServerCommandSource> BANNED_PLAYER_NAMES =
            (ctx, b) -> CommandSource.suggestMatching(bannedNames(), b);
    private static final SuggestionProvider<ServerCommandSource> BANNED_IPS_LIST =
            (ctx, b) -> CommandSource.suggestMatching(bannedIpList(), b);
    private static final SuggestionProvider<ServerCommandSource> OP_CANDIDATES =
            (ctx, b) -> CommandSource.suggestMatching(nonOpOnlineNames(ctx.getSource().getServer()), b);
    private static final SuggestionProvider<ServerCommandSource> BAN_CANDIDATES =
            (ctx, b) -> CommandSource.suggestMatching(unbannedOnlineNames(ctx.getSource().getServer()), b);
    // 현재 OP인 플레이어 이름 자동완성 (deop 용)
    private static final SuggestionProvider<ServerCommandSource> PENDING_NAMES =
            (ctx, b) -> CommandSource.suggestMatching(AdmitList.pendingNames(), b);
    private static final SuggestionProvider<ServerCommandSource> ADMITTED_NAMES =
            (ctx, b) -> CommandSource.suggestMatching(AdmitList.trustedNames(), b);
    private static final SuggestionProvider<ServerCommandSource> OP_NAMES =
            (ctx, b) -> {
                java.util.Set<String> all = new java.util.LinkedHashSet<>(java.util.Arrays.asList(ctx.getSource().getServer().getPlayerManager().getOpNames()));
                all.addAll(OpList.names());
                return CommandSource.suggestMatching(all, b);
            };
    //?}

    /** 정원에 세는 인원 — 개발자·서포터도 유령 취급하지 않고 그대로 센다. 정원이 실제로 차면 그
     * 특권도 뒤에 들어오는 일반 유저를 막는 데는 그대로 쓰인다(정원을 무시하고 "밀고 들어가는" 건
     * 특권을 가진 자기 자신뿐 — checkCanJoin의 !hasPerk 조건 참고). */
    public static int countedPlayers(MinecraftServer server) {
        return onlinePlayers(server).size();
    }

    // -------------------------------------------------------------------------
    // 로그인(LOGIN) 단계 밴 체크 — PlayerManagerMixin 에서 호출
    // -------------------------------------------------------------------------

    /**
     * 바닐라 {@code PlayerManager#checkCanJoin} 과 동일한 계약.
     * 거부 사유 Text 를 반환하면 플레이어는 월드에 스폰되기 전에 끊기므로
     * join/left 채팅 메시지가 남지 않는다. 통과면 null.
     */
    //? if >=26.1 {
    /*public static Component checkCanJoin(MinecraftServer server, SocketAddress address, GameProfile profile) {
    *///?} else {
    public static Text checkCanJoin(MinecraftServer server, SocketAddress address, GameProfile profile) {
    //?}
        if (server == null || profile == null) return null;
        // 방장(싱글플레이 오너)은 어떤 경우에도 막지 않는다
        if (isHost(server, profile)) return null;

        String realIp = resolveRealIp(address);
        if (realIp != null) uuidToRealIp.put(profileId(profile), realIp);
        if (address instanceof InetSocketAddress isa) { // 이 접속자의 통신 방식 — 터널 포트로 찾는다
            java.util.function.Supplier<Boolean> type = tunnelPortType.get(isa.getPort());
            if (type != null) uuidToType.put(profileId(profile), type);
            else uuidToType.remove(profileId(profile));
        }

        // IP는 로그에 남기지 않는다 — 방장이 버그 리포트로 로그를 그대로 공유하면
        // 접속자의 실제 IP가 텍스트로 박제된다. 닉네임만으로 충분히 추적 가능.
        String uuid = profileId(profile).toString();
        if (isPlayerBanned(uuid)) {
            LOG.info("[instant-p2p] login refused (banned): {}", profileName(profile));
            return msgFb("msg.login_banned", "§cYou are banned: %s", getBanReason(uuid));
        }
        // 등급자에게 추방당한 상태라면 그 추방을 건 사람들이 전부 나가거나 풀어줄 때까지 재입장
        // 자체를 막는다(ExpelManager 클래스 주석 참고) — 방장은 이 지점에 오기 전에 이미 위에서
        // 통과됐으니 방장이 여기서 걸릴 일은 없다.
        if (ExpelList.isExpelled(profileId(profile))) {
            LOG.info("[instant-p2p] login refused (expelled): {}", profileName(profile));
            return msgKey("instant-p2p.msg.still_expelled");
        }
        if (!WhiteList.canJoin(uuid)) {
            LOG.info("[instant-p2p] login refused (not whitelisted): {}", profileName(profile));
            return msgKey("instant-p2p.msg.not_whitelisted");
        }
        if (realIp != null && isIpBanned(realIp)) {
            LOG.info("[instant-p2p] login refused (ip banned): {}", profileName(profile));
            return msgFb("msg.login_ip_banned", "§cYour IP is banned: %s", getIpBanReason(realIp));
        }
        // 아래 정원 판정(hasPerk)과, 바로 뒤에 계산돼 캐시되는 탭 목록 배지가 이 순간의 등급
        // 목록으로 결정된다 — 그래서 여기서 짧게 기다려 roles.json을 최신으로 맞춘다. 이게 없으면
        // 새로고침이 비동기라 첫 접속만 낡은 등급으로 처리되고 두 번째 접속부터 맞았다.
        // 밴·추방·화이트리스트·IP 밴으로 이미 거절될 사람 앞에서는 기다리지 않는다 — 그런 계정이 접속을 반복해 방장의 서버 스레드를 붙들지 못하게.
        if (loginTooOften(profileId(profile))) {
            LOG.info("[instant-p2p] login refused (rejoining too often): {}", profileName(profile));
            return msgFb("msg.login_throttled", "§cYou are reconnecting too often — please wait a couple of minutes");
        }
        RoomRoles.ensureFreshForLogin(server);
        // 정원 초과도 같은 지점에서 막아야 join/left 로그가 안 남는다 — 제작자·서포터는 정원을 무시한다
        int max = roomMaxPlayers;
        if (max > 0 && !kfc.udp.client.DevBadge.hasPerk(profileId(profile)) && countedPlayers(server) >= max) {
            return msgKey("instant-p2p.msg.room_full", max);
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // 커맨드 등록
    // -------------------------------------------------------------------------

    /** openToLan 후 커맨드 매니저 재초기화로 날아간 명령어 재등록 */
    public static void reregisterToDispatcher(MinecraftServer server) {
        //? if >=26.1 {
        /*var dispatcher = server.getCommands().getDispatcher();
        *///?} else {
        var dispatcher = server.getCommandManager().getDispatcher();
        //?}
        registerBanCommands(dispatcher);
    }

    //? if >=26.1 {
    /*private static void registerBanCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
    *///?} else {
    private static void registerBanCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
    //?}
        // ban <player> [<reason>]
        dispatcher.register(literal("ban")
                .requires(requireAdminOrHost())
                .then(argument("player", StringArgumentType.word())
                        .suggests(BAN_CANDIDATES)
                        .executes(ctx -> executeBan(ctx.getSource(),
                                StringArgumentType.getString(ctx, "player"), null))
                        .then(argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> executeBan(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player"),
                                        StringArgumentType.getString(ctx, "reason"))))));

        // ban-ip <player|ip> [<reason>]
        dispatcher.register(literal("ban-ip")
                .requires(requireAdminOrHost())
                .then(argument("target", StringArgumentType.word())
                        .executes(ctx -> executeBanIp(ctx.getSource(),
                                StringArgumentType.getString(ctx, "target"), null))
                        .then(argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> executeBanIp(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "target"),
                                        StringArgumentType.getString(ctx, "reason"))))));

        // pardon <player>
        dispatcher.register(literal("pardon")
                .requires(requireAdminOrHost())
                .then(argument("player", StringArgumentType.word())
                        .suggests(BANNED_PLAYER_NAMES)
                        .executes(ctx -> executePardon(ctx.getSource(),
                                StringArgumentType.getString(ctx, "player")))));

        // pardon-ip <ip>
        dispatcher.register(literal("pardon-ip")
                .requires(requireAdminOrHost())
                .then(argument("ip", StringArgumentType.word())
                        .suggests(BANNED_IPS_LIST)
                        .executes(ctx -> executePardonIp(ctx.getSource(),
                                StringArgumentType.getString(ctx, "ip")))));

        // kick <player> [<reason>]
        dispatcher.register(literal("kick")
                .requires(requireAdminOrHost())
                .then(argument("player", StringArgumentType.word())
                        .suggests(ONLINE_PLAYERS)
                        .executes(ctx -> executeKick(ctx.getSource(),
                                StringArgumentType.getString(ctx, "player"), null))
                        .then(argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> executeKick(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "player"),
                                        StringArgumentType.getString(ctx, "reason"))))));

        // op <player> — 방장 전용(requireHost)
        dispatcher.register(literal("op")
                .requires(requireHost())
                .then(argument("player", StringArgumentType.word())
                        .suggests(OP_CANDIDATES)
                        .executes(ctx -> executeOp(ctx.getSource(),
                                StringArgumentType.getString(ctx, "player")))));

        // admit / deny / unadmit <player> — 방장 전용: 관전 대기 중인 새 접속자를 허용·거절하고, 허용 목록에서 뺀다(AdmitGate)
        dispatcher.register(literal("admit")
                .requires(requireHostNoConfirm())
                .then(argument("player", StringArgumentType.word())
                        .suggests(PENDING_NAMES)
                        .executes(ctx -> executeAdmit(ctx.getSource(), StringArgumentType.getString(ctx, "player"), 0))));
        dispatcher.register(literal("deny")
                .requires(requireHostNoConfirm())
                .then(argument("player", StringArgumentType.word())
                        .suggests(PENDING_NAMES)
                        .executes(ctx -> executeAdmit(ctx.getSource(), StringArgumentType.getString(ctx, "player"), 1))));
        dispatcher.register(literal("unadmit")
                .requires(requireHostNoConfirm())
                .then(argument("player", StringArgumentType.word())
                        .suggests(ADMITTED_NAMES)
                        .executes(ctx -> executeAdmit(ctx.getSource(), StringArgumentType.getString(ctx, "player"), 2))));

        // deop <player> — 방장 전용
        dispatcher.register(literal("deop")
                .requires(requireHost())
                .then(argument("player", StringArgumentType.word())
                        .suggests(OP_NAMES)
                        .executes(ctx -> executeDeop(ctx.getSource(),
                                StringArgumentType.getString(ctx, "player")))));

        // "ban"/"ban-ip"/"pardon"/"pardon-ip"/"kick"/"op"/"deop"은 바닐라도 등록하는
        // 이름이라, 위 .requires()가 addChild() 병합 과정에서 조용히 버려지고 바닐라 쪽
        // requirement가 그대로 남아있을 수 있다 — 실제로 트리에 남은 노드를 찾아
        // 강제로 덮어쓴다. CommandNodeAccessor 클래스 주석 참고.
        forceRequirement(dispatcher, "ban", requireAdminOrHost());
        forceRequirement(dispatcher, "ban-ip", requireAdminOrHost());
        forceRequirement(dispatcher, "pardon", requireAdminOrHost());
        forceRequirement(dispatcher, "pardon-ip", requireAdminOrHost());
        forceRequirement(dispatcher, "kick", requireAdminOrHost());
        // 예전엔 op/deop도 위와 같은 조건으로 덮어써서, 방장 전용이라는 .requires(requireHost())가 무시됐다.
        forceRequirement(dispatcher, "op", requireHost());
        forceRequirement(dispatcher, "deop", requireHost());
    }

    //? if >=26.1 {
    /*private static void forceRequirement(CommandDispatcher<CommandSourceStack> dispatcher, String name,
                                         Predicate<CommandSourceStack> requirement) {
        var node = dispatcher.getRoot().getChild(name);
        if (node instanceof kfc.udp.client.mixin.chat.CommandNodeAccessor accessor) {
            accessor.kfcudp$setRequirement(requirement);
        }
    }
    *///?} else {
    private static void forceRequirement(CommandDispatcher<ServerCommandSource> dispatcher, String name,
                                         Predicate<ServerCommandSource> requirement) {
        var node = dispatcher.getRoot().getChild(name);
        if (node instanceof kfc.udp.client.mixin.chat.CommandNodeAccessor accessor) {
            accessor.kfcudp$setRequirement(requirement);
        }
    }
    //?}

    public static void registerCommands() {
        load();
        OpList.load(); // config/instant-p2p/ops.json — 방을 열 때 다시 읽는다
        AdmitList.load();    // config/instant-p2p/admitted.json — 관전 대기에서 허용했던 사람들
        AdmitGate.registerTick(); // 대기자를 들어온 자리·시점에 고정
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                registerBanCommands(dispatcher));
    }

    // -------------------------------------------------------------------------
    // 커맨드 실행
    // -------------------------------------------------------------------------

    // 실행부는 에라 공용 — 시그니처 줄만 분기하고 본문은 한 벌만 둔다(registerBanCommands와 같은 방식).
    // Yarn/Mojang에서 이름만 다른 서버 API는 위쪽 "버전 호환 헬퍼"의 feedback/isHosting/
    // playerByUuid/playerByName/onlinePlayers/disconnect로 감싸 뒀다.
    //? if >=26.1 {
    /*private static int executeBan(CommandSourceStack src, String name, String reason) {
    *///?} else {
    private static int executeBan(ServerCommandSource src, String name, String reason) {
    //?}
        MinecraftServer server = src.getServer();

        // LAN이 열려 있지 않으면 ban 불가
        if (!isHosting(server)) {
            feedbackFb(src, "cmd.not_hosting", "§cOnly available while hosting a room.");
            return 0;
        }

        // 접속 중이 아니어도 Mojang API/usercache로 조회 (바닐라 ban과 동일)
        ProfileLookup lookup = lookupProfile(server, name);
        if (lookup == null) {
            feedbackFb(src, "cmd.player_not_found", "§cCould not find a player named %s", name);
            return 0;
        }

        // 서버 오너(호스터)는 ban 불가
        GameProfile syntheticProfile = new GameProfile(lookup.id(), lookup.name());
        if (isHost(server, syntheticProfile)) {
            feedbackFb(src, "cmd.ban_owner", "§cYou cannot ban the room owner.");
            return 0;
        }

        if (isPlayerBanned(lookup.id().toString())) {
            feedbackFb(src, "cmd.ban_already", "§cNothing changed. The player is already banned");
            return 0;
        }

        String r = reason != null ? reason : "Banned by operator.";
        banPlayer(lookup.id().toString(), lookup.name(), r);
        var online = playerByUuid(server, lookup.id());
        if (online != null) {
            disconnectFb(online, "msg.disc_banned", "§cYou have been banned: %s", r);
        }
        feedbackFb(src, "cmd.banned", "§aBanned %s", lookup.name());
        return 1;
    }

    //? if >=26.1 {
    /*private static int executeBanIp(CommandSourceStack src, String target, String reason) {
    *///?} else {
    private static int executeBanIp(ServerCommandSource src, String target, String reason) {
    //?}
        MinecraftServer server = src.getServer();

        // LAN이 열려 있지 않으면 ban-ip 불가
        if (!isHosting(server)) {
            feedbackFb(src, "cmd.not_hosting", "§cOnly available while hosting a room.");
            return 0;
        }

        // 플레이어 이름으로 입력된 경우 IP로 변환, 아니면 직접 IP로 취급
        String ip = target;
        var p = playerByName(server, target);
        if (p != null) {
            // 서버 오너(호스터)는 ban-ip 불가
            if (isHost(server, p.getGameProfile())) {
                feedbackFb(src, "cmd.ban_owner", "§cYou cannot ban the room owner.");
                return 0;
            }
            // p.getIp() 는 터널 때문에 항상 127.0.0.1 → 로그인 때 기록한 실제 IP 사용
            ip = realIpOf(profileId(p.getGameProfile()));
            if (ip == null || ip.startsWith("127.")) {
                feedbackFb(src, "cmd.ip_unresolved", "§cCannot resolve the real IP of %s.", target);
                return 0;
            }
        }

        if (isIpBanned(ip)) {
            feedbackFb(src, "cmd.ip_ban_already", "§cNothing changed. That IP is already banned");
            return 0;
        }

        String r = reason != null ? reason : "Banned by operator.";
        banIp(ip, r);
        final String finalIp = ip;
        for (var sp : onlinePlayers(server)) {
            if (isHost(server, sp.getGameProfile())) continue;
            if (finalIp.equals(realIpOf(profileId(sp.getGameProfile())))) {
                disconnectFb(sp, "msg.disc_ip_banned", "§cYour IP has been banned: %s", r);
            }
        }
        if (p != null) feedbackFb(src, "cmd.ip_banned_player", "§aBanned the IP of %s (tag %s)", target, ipTag(finalIp));
        else feedbackFb(src, "cmd.ip_banned", "§aBanned IP: %s", finalIp);
        return 1;
    }

    //? if >=26.1 {
    /*private static int executePardon(CommandSourceStack src, String name) {
    *///?} else {
    private static int executePardon(ServerCommandSource src, String name) {
    //?}
        if (bannedNames().stream().noneMatch(n -> n.equalsIgnoreCase(name))) {
            feedbackFb(src, "cmd.pardon_none", "§cNothing changed. The player is not banned");
            return 0;
        }
        pardonPlayer(name);
        feedbackFb(src, "cmd.unbanned", "§aUnbanned %s", name);
        return 1;
    }

    //? if >=26.1 {
    /*private static int executePardonIp(CommandSourceStack src, String ip) {
    *///?} else {
    private static int executePardonIp(ServerCommandSource src, String ip) {
    //?}
        String banned = resolveBannedIp(ip);
        if (!isIpBanned(banned)) {
            feedbackFb(src, "cmd.pardon_ip_none", "§cNothing changed. That IP is not banned");
            return 0;
        }
        pardonIp(banned);
        feedbackFb(src, "cmd.ip_unbanned", "§aUnbanned IP: %s", ip); // 사용자가 친 값(표식 또는 IP)만 되돌려 준다
        return 1;
    }

    //? if >=26.1 {
    /*private static int executeKick(CommandSourceStack src, String name, String reason) {
    *///?} else {
    private static int executeKick(ServerCommandSource src, String name, String reason) {
    //?}
        MinecraftServer server = src.getServer();

        if (!isHosting(server)) {
            feedbackFb(src, "cmd.not_hosting", "§cOnly available while hosting a room.");
            return 0;
        }

        var target = playerByName(server, name);
        if (target == null) {
            feedbackFb(src, "cmd.player_not_found", "§cCould not find a player named %s", name);
            return 0;
        }
        if (isHost(server, target.getGameProfile())) {
            feedbackFb(src, "cmd.kick_owner", "§cYou cannot kick the room owner.");
            return 0;
        }

        String r = reason != null ? reason : "Kicked by an operator.";
        disconnect(target, "§c" + r);
        feedbackFb(src, "cmd.kicked", "§aKicked %s", profileName(target.getGameProfile()));
        return 1;
    }

    //? if >=26.1 {
    /*private static int executeOp(CommandSourceStack src, String name) {
    *///?} else {
    private static int executeOp(ServerCommandSource src, String name) {
    //?}
        MinecraftServer server = src.getServer();

        if (!isHosting(server)) {
            feedbackFb(src, "cmd.not_hosting", "§cOnly available while hosting a room.");
            return 0;
        }

        ProfileLookup lookup = lookupProfile(server, name);
        if (lookup == null) {
            feedbackFb(src, "cmd.player_not_found", "§cCould not find a player named %s", name);
            return 0;
        }

        // OP 의 기준은 파일(ops.json) — 월드 OP 목록에만 있는 사람은 파일에 올려 준다. 둘 다 있으면 "바뀐 것 없음".
        boolean inWorld = isOp(server, new GameProfile(lookup.id(), lookup.name()));
        boolean inFile = OpList.contains(lookup.id().toString());
        if (inWorld && inFile) {
            feedbackFb(src, "cmd.op_already", "§cNothing changed. The player already is an operator");
            return 0;
        }
        grantOpAtLevel(server, lookup, 2); // 통합 서버 기본 레벨 — ban·kick 은 우리 명령이 OP 목록 소속으로 판단하므로 레벨이 더 높을 필요가 없다
        OpList.noteGranted(lookup.id().toString()); // 방을 닫을 때 월드 OP 목록에서 내린다(파일에는 남는다)
        OpList.add(lookup.id().toString(), lookup.name());
        feedbackFb(src, "cmd.opped", "§aMade %s a server operator", lookup.name());
        return 1;
    }

    // mode 0 = 허용, 1 = 거절(내보냄), 2 = 허용 목록에서 뺌
    //? if >=26.1 {
    /*private static int executeAdmit(CommandSourceStack src, String name, int mode) {
    *///?} else {
    private static int executeAdmit(ServerCommandSource src, String name, int mode) {
    //?}
        MinecraftServer server = src.getServer();
        if (!isHosting(server)) {
            feedbackFb(src, "cmd.not_hosting", "§cOnly available while hosting a room.");
            return 0;
        }
        int r = mode == 0 ? AdmitGate.admit(server, name) : mode == 1 ? AdmitGate.deny(server, name) : AdmitList.untrust(name);
        if (r == 0) {
            if (mode == 2) feedbackFb(src, "cmd.unadmit_none", "§cNothing changed. %s is not on the admitted list", name);
            else feedbackFb(src, "cmd.admit_none", "§cNobody named %s is waiting to be admitted", name);
            return 0;
        }
        feedbackFb(src, mode == 0 ? "cmd.admit_ok" : mode == 1 ? "cmd.deny_ok" : "cmd.unadmit_ok",
                mode == 0 ? "§aAdmitted %s" : mode == 1 ? "§aRemoved %s" : "§aRemoved %s from the admitted list", name);
        return 1;
    }

    //? if >=26.1 {
    /*private static int executeDeop(CommandSourceStack src, String name) {
    *///?} else {
    private static int executeDeop(ServerCommandSource src, String name) {
    //?}
        MinecraftServer server = src.getServer();

        ProfileLookup lookup = lookupProfile(server, name);
        if (lookup == null) {
            feedbackFb(src, "cmd.player_not_found", "§cCould not find a player named %s", name);
            return 0;
        }

        boolean inWorld = isOp(server, new GameProfile(lookup.id(), lookup.name()));
        boolean inFile = OpList.contains(lookup.id().toString());
        if (!inWorld && !inFile) {
            feedbackFb(src, "cmd.deop_none", "§cNothing changed. The player is not an operator");
            return 0;
        }
        if (inWorld) revokeOp(server, lookup);
        OpList.remove(lookup.id().toString()); // 파일에서도 뺀다 — 다음 방부터 OP 가 되지 않는다
        feedbackFb(src, "cmd.deopped", "§aMade %s no longer a server operator", lookup.name());
        return 1;
    }
}
