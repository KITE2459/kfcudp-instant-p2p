package kfc.udp.client.moderation;

import kfc.udp.client.KfcudpClient;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.game.ModerationServer;
import kfc.udp.core.game.RoomContext;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;

//? if >=26.1 {
/*import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
//?}

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * 마인크래프트 쪽 어댑터 — core 의 game-api({@link GameServer}·{@link GamePlayer}·{@link RoomContext})를 이 버전의 서버 객체로 구현한다.
 * 버전·매핑(Yarn/Mojang)마다 갈리는 접근은 이 파일에만 있고, 입장 허용 로직({@code AdmitFlow})은 core 에 한 벌이다.
 * 서버 객체는 호출마다 {@link #bind} 로 알려 준다(서버는 방을 열 때마다 새로 뜰 수 있다).
 */
public final class McGame implements ModerationServer, RoomContext {

    private volatile MinecraftServer server;

    /** 지금 이 호출이 다루는 서버. */
    public McGame bind(MinecraftServer s) {
        this.server = s;
        return this;
    }

    // ── 방 상태(RoomContext) ─────────────────────────────────────────────────────
    @Override public boolean roomActive() { return kfc.udp.core.room.HostRoom.isRoomActive(); }
    @Override public boolean approvalGate() { return P2PConfig.isApprovalGate(); }
    @Override public UUID hostUuid() { return kfc.udp.client.room.RoomHosting.currentHostUuid(); }
    @Override public String activeGameMode() { return kfc.udp.client.room.RoomHosting.getActiveGameMode().name().toLowerCase(Locale.ROOT); }

    // ── 버전과 무관한 서버 일 ────────────────────────────────────────────────────
    @Override public void execute(Runnable r) { server.execute(r); }
    @Override public void runCommand(String command) { P2PBanManager.runServerCommand(server, command); }
    @Override public boolean isOperator(UUID id, String name) {
        return P2PBanManager.isOpProfile(server, new P2PBanManager.ProfileLookup(id, name));
    }
    @Override public void kickByName(String name, String key, String fallback) { P2PBanManager.kickByName(server, name, key, fallback); }
    @Override public void overlayByName(String name, String key, String fallback) { P2PBanManager.overlayByName(server, name, key, fallback); }

    // ── 관리 명령(ModerationServer) — 버전과 무관한 것 ─────────────────────────────
    @Override public boolean hosting() { return P2PBanManager.isHosting(server); }
    @Override public boolean isHost(UUID id, String name) { return P2PBanManager.isHost(server, new GameProfile(id, name)); }
    @Override public Optional<GamePlayer> playerByName(String name) {
        var sp = P2PBanManager.playerByName(server, name);
        return sp == null ? Optional.empty() : Optional.of(wrap(sp));
    }
    @Override public Optional<Profile> lookupProfile(String name) {
        P2PBanManager.ProfileLookup p = P2PBanManager.lookupProfile(server, name);
        return p == null ? Optional.empty() : Optional.of(new Profile(p.id(), p.name()));
    }
    @Override public void grantOp(Profile p, int level) { P2PBanManager.grantOpPublic(server, new P2PBanManager.ProfileLookup(p.id(), p.name()), level); }
    @Override public void revokeOp(Profile p) { P2PBanManager.revokeOpPublic(server, new P2PBanManager.ProfileLookup(p.id(), p.name())); }

    /** 서버 플레이어 객체를 game-api 플레이어로 감싼다. */
    //? if >=26.1 {
    /*public GamePlayer wrap(ServerPlayer p) { return new P(p); }
    *///?} else {
    public GamePlayer wrap(ServerPlayerEntity p) { return new P(p); }
    //?}

    // ── 서버 객체를 만지는 것(버전별) ────────────────────────────────────────────
    //? if >=26.1 {
    /*@Override public Optional<GamePlayer> player(UUID id) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        return sp == null ? Optional.empty() : Optional.of(new P(sp));
    }

    @Override public List<GamePlayer> players() {
        List<GamePlayer> out = new ArrayList<>();
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) out.add(new P(sp));
        return out;
    }

    @Override public void removeFromTabList(GamePlayer to, Collection<UUID> ids) {
        ((P) to).raw.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(new ArrayList<>(ids)));
    }

    @Override public void addToTabListForAll(UUID id) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null) server.getPlayerList().broadcastAll(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(sp)));
    }

    @Override public void kick(GamePlayer p, String key, String fallback, Object... args) { P2PBanManager.kickFb(((P) p).raw, key, fallback, args); }

    @Override public void kickLiteral(GamePlayer p, String text) { P2PBanManager.disconnect(((P) p).raw, text); }


    @Override public void kickNaming(GamePlayer target, String translationKey, UUID actor) {
        ServerPlayer a = server.getPlayerList().getPlayer(actor);
        ((P) target).raw.connection.disconnect(Component.translatable(translationKey, a != null ? a.getName() : Component.literal("?")));
    }

    @Override public void overlay(GamePlayer p, String key, String fallback) { P2PBanManager.overlayFb(((P) p).raw, key, fallback); }

    @Override public void sendHoldNotice(GamePlayer host, Object joinMessage, String name) {
        ((P) host).raw.sendSystemMessage(((Component) joinMessage).copy()
                .append(Component.literal(" "))
                .append(Component.translatable("instant-p2p.msg.admit_button").setStyle(runStyle("/admit " + name)))
                .append(Component.literal(" "))
                .append(Component.translatable("instant-p2p.msg.deny_button").setStyle(runStyle("/deny " + name))));
    }

    // 게임 안 플레이어 한 명.
    private static final class P implements GamePlayer {
        final ServerPlayer raw;
        P(ServerPlayer raw) { this.raw = raw; }
        @Override public UUID id() { return raw.getUUID(); }
        @Override public String name() { return P2PBanManager.profileName(raw.getGameProfile()); }
        @Override public double x() { return raw.getX(); }
        @Override public double y() { return raw.getY(); }
        @Override public double z() { return raw.getZ(); }
        @Override public float yaw() { return raw.getYRot(); }
        @Override public float pitch() { return raw.getXRot(); }
        @Override public boolean isSpectator() { return raw.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR; }
        @Override public boolean setSpectator() { return raw.setGameMode(net.minecraft.world.level.GameType.SPECTATOR); }
        @Override public boolean isInvisible() { return raw.isInvisible(); }
        // 투명 — 원래 투명 효과(포션)를 가진 사람은 풀어도 투명으로 둔다.
        @Override public void setHidden(boolean on) { raw.setInvisible(on || raw.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY)); }
        @Override public boolean cameraIsSelf() { return raw.getCamera() == raw; }
        @Override public void resetCamera() { raw.setCamera(raw); }
        @Override public void teleport(double x, double y, double z, float yaw, float pitch) {
            raw.teleportTo((net.minecraft.server.level.ServerLevel) raw.level(), x, y, z, java.util.Set.of(), yaw, pitch, false);
        }
        @Override public void sendChat(Object message) { raw.sendSystemMessage((Component) message); }
    }
    *///?} else {
    @Override public Optional<GamePlayer> player(UUID id) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        return sp == null ? Optional.empty() : Optional.of(new P(sp));
    }

    @Override public List<GamePlayer> players() {
        List<GamePlayer> out = new ArrayList<>();
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) out.add(new P(sp));
        return out;
    }

    @Override public void removeFromTabList(GamePlayer to, Collection<UUID> ids) {
        ((P) to).raw.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket(new ArrayList<>(ids)));
    }

    @Override public void addToTabListForAll(UUID id) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        if (sp != null) server.getPlayerManager().sendToAll(net.minecraft.network.packet.s2c.play.PlayerListS2CPacket.entryFromPlayer(List.of(sp)));
    }

    @Override public void kick(GamePlayer p, String key, String fallback, Object... args) { P2PBanManager.kickFb(((P) p).raw, key, fallback, args); }

    @Override public void kickLiteral(GamePlayer p, String text) { P2PBanManager.disconnect(((P) p).raw, text); }


    @Override public void kickNaming(GamePlayer target, String translationKey, UUID actor) {
        ServerPlayerEntity a = server.getPlayerManager().getPlayer(actor);
        ((P) target).raw.networkHandler.disconnect(Text.translatable(translationKey, a != null ? a.getName() : Text.literal("?")));
    }

    @Override public void overlay(GamePlayer p, String key, String fallback) { P2PBanManager.overlayFb(((P) p).raw, key, fallback); }

    @Override public void sendHoldNotice(GamePlayer host, Object joinMessage, String name) {
        ((P) host).raw.sendMessage(((Text) joinMessage).copy()
                .append(Text.literal(" "))
                .append(Text.translatable("instant-p2p.msg.admit_button").setStyle(runStyle("/admit " + name)))
                .append(Text.literal(" "))
                .append(Text.translatable("instant-p2p.msg.deny_button").setStyle(runStyle("/deny " + name))));
    }

    /** 게임 안 플레이어 한 명. */
    private static final class P implements GamePlayer {
        final ServerPlayerEntity raw;
        P(ServerPlayerEntity raw) { this.raw = raw; }
        @Override public UUID id() { return raw.getUuid(); }
        @Override public String name() { return P2PBanManager.profileName(raw.getGameProfile()); }
        @Override public double x() { return raw.getX(); }
        @Override public double y() { return raw.getY(); }
        @Override public double z() { return raw.getZ(); }
        @Override public float yaw() { return raw.getYaw(); }
        @Override public float pitch() { return raw.getPitch(); }
        @Override public boolean isSpectator() { return raw.interactionManager.getGameMode() == net.minecraft.world.GameMode.SPECTATOR; }
        @Override public boolean setSpectator() { return raw.changeGameMode(net.minecraft.world.GameMode.SPECTATOR); }
        @Override public boolean isInvisible() { return raw.isInvisible(); }
        // 투명 — 원래 투명 효과(포션)를 가진 사람은 풀어도 투명으로 둔다.
        @Override public void setHidden(boolean on) { raw.setInvisible(on || raw.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.INVISIBILITY)); }
        @Override public boolean cameraIsSelf() { return raw.getCameraEntity() == raw; }
        @Override public void resetCamera() { raw.setCameraEntity(raw); }
        @Override public void teleport(double x, double y, double z, float yaw, float pitch) {
            raw.networkHandler.requestTeleport(x, y, z, yaw, pitch);
        }
        @Override public void sendChat(Object message) { raw.sendMessage((Text) message, false); }
    }
    //?}

    // ClickEvent 가 1.21.5 부터 레코드(RunCommand)로 바뀌었다(KfcudpClient 의 copyOnClick 과 같은 이유).
    //? if >=1.21.5 <26.1 {
    private static Style runStyle(String cmd) {
        return Style.EMPTY.withClickEvent(new ClickEvent.RunCommand(cmd));
    }
    //?}
    //? if >=26.1 {
    /*private static Style runStyle(String cmd) {
        return Style.EMPTY.withClickEvent(new ClickEvent.RunCommand(cmd));
    }
    *///?}
    //? if <1.21.5 {
    /*private static Style runStyle(String cmd) {
        return Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd));
    }
    *///?}
}
