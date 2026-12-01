package kfc.udp.client.moderation;
import kfc.udp.core.moderation.WhiteList;

import kfc.udp.client.chatguard.ChatGuard;
import kfc.udp.core.util.JsonFiles;
import kfc.udp.core.config.P2PConfig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kfc.udp.client.KfcudpClient;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 새 접속자는 <b>관전으로 시작</b>하고, 방장이 허용하면 처음 들어온 자리(월드 스폰)에서 방의 게임 모드로 입장한다 — 방장이 켠 방에서만(설정 {@link P2PConfig#isApprovalGate()}).
 * 낯선 사람(또는 알트 계정)이 들어오자마자 건물을 부수거나 함정을 파는 일을 막는 방장용 도구이고, 사람을 추측하는 규칙이 아니라 방장이 직접 정하는 규칙이다.
 * <ul>
 *   <li>방장, OP, 화이트리스트 사람, <b>예전에 허용한 사람</b>은 바로 입장한다. 허용한 사람은 {@code config/instant-p2p/admitted.json}에 남아 다음 방에서도 다시 묻지 않는다
 *       ({@code /unadmit} 으로 뺀다). 그래서 단골 친구는 첫 한 번만 허용하면 된다.</li>
 *   <li>대기 중에는 관전 모드이고 채팅은 할 수 없다({@link ChatGuard}). 방장에게는 [허용] [내보내기] 단추가 달린 안내가 뜬다 — {@code /admit}, {@code /deny} 와 같다.</li>
 *   <li>"처음 접속"의 기준은 "허용 목록에 없는 사람"이다 — 방을 연 시점이냐 월드에 들어온 시점이냐를 따지지 않는다(둘이 거의 같은 순간이고, 목록이 세션을 넘어 이어진다).</li>
 * </ul>
 * 게임 모드·텔레포트는 서버 명령으로 한다(버전마다 다른 API 를 피한다). 이름은 마인크래프트 규칙({@code [A-Za-z0-9_]})만 받는다.
 */
public final class AdmitGate {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p");
    private static final Path FILE = Path.of("config", "instant-p2p", "admitted.json");
    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");

    /** 입장을 기다리는 사람 — 들어온 자리(새로 온 사람이면 월드 스폰)와 보는 방향을 기억해 두었다가 허용하면 그대로 돌려준다. */
    private record Pending(String name, double x, double y, double z, float yaw, float pitch, long at) {}

    /** 대기 시간 상한 — 방장이 자리를 비워도 대기자가 방 정원을 영원히 차지하지 못하게 한다(내보낼 뿐이라 다시 들어오면 된다). */
    private static final long PENDING_TTL_MS = 10 * 60_000L;

    private static final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    /** 허용한 사람 — uuid(소문자) → 이름. 파일에 남는다. */
    private static final Map<String, String> trusted = new LinkedHashMap<>();

    private AdmitGate() {}

    /** 마지막으로 읽거나 쓴 admitted.json 의 수정 시각(없으면 -1) — 접속 때마다 비교해, 파일을 지우거나 고치면 게임을 다시 켜지 않아도 반영한다. */
    private static long loadedStamp = Long.MIN_VALUE;

    private static long stamp() {
        try {
            return Files.getLastModifiedTime(FILE).toMillis();
        } catch (IOException e) {
            return -1;
        }
    }

    public static synchronized void load() {
        trusted.clear();
        loadedStamp = stamp();
        JsonArray arr = JsonFiles.readArray(FILE);
        if (arr == null) return;
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                String uuid = o.get("uuid").getAsString().toLowerCase(Locale.ROOT);
                UUID.fromString(uuid);
                trusted.put(uuid, o.has("name") ? o.get("name").getAsString() : "?");
            } catch (Exception ex) {
                LOG.warn("[instant-p2p] skipped a bad admitted.json entry");
            }
        }
    }

    private static synchronized void save() {
        JsonArray arr = new JsonArray();
        trusted.forEach((u, n) -> {
            JsonObject o = new JsonObject();
            o.addProperty("uuid", u);
            o.addProperty("name", n);
            arr.add(o);
        });
        JsonFiles.writeAtomic(FILE, arr);
        loadedStamp = stamp();
    }

    private static synchronized boolean isTrusted(UUID id) {
        if (stamp() != loadedStamp) load(); // 파일이 바뀌었으면(지웠으면) 다시 읽는다
        return trusted.containsKey(id.toString().toLowerCase(Locale.ROOT));
    }

    public static boolean isPending(UUID id) {
        return pending.containsKey(id);
    }

    public static List<String> pendingNames() {
        List<String> out = new ArrayList<>();
        pending.values().forEach(p -> out.add(p.name()));
        return out;
    }

    /**
     * 방이 닫히면 대기자의 게임 모드를 되돌리고 기록을 지운다(허용 목록은 남는다). 되돌리지 않으면 관전 모드가 방장 월드의 그 사람 데이터에 저장돼,
     * 나중에 그 사람이 허용돼 바로 들어와도 관전으로 시작한다. 연결을 끊기 <b>전에</b> 불러야 한다(끊긴 뒤에는 이미 저장됐다).
     */
    public static void reset(MinecraftServer server) {
        for (Map.Entry<UUID, Pending> e : pending.entrySet()) {
            setHidden(server, e.getKey(), false);
            restoreMode(server, e.getValue().name());
        }
        pending.clear();
        heldJoin.clear();
    }

    /** 대기 중에 나갔다 — 게임 모드를 되돌린다(플레이어 데이터가 저장되기 전인 DISCONNECT 시점에 부른다). */
    public static void onLeave(MinecraftServer server, UUID id) {
        Pending p = pending.remove(id);
        heldJoin.remove(id);
        if (p != null) {
            setHidden(server, id, false); // 투명 상태가 방장 월드의 그 사람 데이터에 저장되지 않게(저장 전인 DISCONNECT 시점)
            restoreMode(server, p.name());
        }
    }

    private static void restoreMode(MinecraftServer server, String name) {
        P2PBanManager.runServerCommand(server, "gamemode " + KfcudpClient.getActiveGameMode().name().toLowerCase(Locale.ROOT) + " " + name);
    }

    // ── 접속 ─────────────────────────────────────────────────────────────────────

    //? if >=26.1 {
    /*public static void onJoin(MinecraftServer server, ServerPlayer p) {
    *///?} else {
    public static void onJoin(MinecraftServer server, ServerPlayerEntity p) {
    //?}
        UUID id = P2PBanManager.profileId(p.getGameProfile());
        String name = P2PBanManager.profileName(p.getGameProfile());
        hideQueue.put(id, 2); // 탭리스트 정리는 바닐라가 플레이어 정보를 다 보낸 뒤(몇 틱 뒤)에 — tick 참고
        if (!shouldHold(server, id, name)) return;
        if (!NAME.matcher(name).matches()) { // 이름으로 명령을 만들므로, 이상한 이름은 들이지 않는다
            P2PBanManager.kickFb(p, "msg.admit_denied", "§cThe host did not admit you.");
            return;
        }
        pending.put(id, new Pending(name, p.getX(), p.getY(), p.getZ(), yaw(p), pitch(p), System.currentTimeMillis()));
        // 명령이 아니라 직접 게임 모드를 바꾼다 — 결과(바뀌었는지)를 로그로 남기려고(이름은 남기지 않는다)
        hidden(p, true); // 탭리스트 정보를 뺐으니 다른 화면에서 관전자로 안 보인다 — 투명으로 만들어 평범한 플레이어처럼 서 있지 않게
        boolean ok = spectate(p);
        LOG.info("[admit] holding a joiner in spectator (changed={})", ok);
        // 접속 직후엔 바닐라가 게임 모드를 마저 정리하는 중일 수 있어, 그 틱이 끝난 뒤 한 번 더 확인해 관전으로 못 박는다(그 사이 허용·퇴장했으면 건너뛴다)
        server.execute(() -> {
            if (pending.containsKey(id)) spectate(p);
        });
        P2PBanManager.overlayFb(p, "msg.admit_wait", "§eYou are watching until the host admits you.");
        // 방장에게는 이미 참여 안내(+단추)가 갔다 — announceHold, 믹스인 PlayerJoinMessageMixin
    }

    //? if >=26.1 {
    /*// 투명 — 원래 투명 효과(포션)를 가진 사람은 풀어도 투명으로 둔다.
    private static void hidden(ServerPlayer sp, boolean on) {
        sp.setInvisible(on || sp.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
    }

    private static void setHidden(MinecraftServer server, UUID id, boolean on) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null) hidden(sp, on);
    }

    private static float yaw(ServerPlayer p) { return p.getYRot(); }
    private static float pitch(ServerPlayer p) { return p.getXRot(); }
    *///?} else {
    // 투명 — 원래 투명 효과(포션)를 가진 사람은 풀어도 투명으로 둔다.
    private static void hidden(ServerPlayerEntity sp, boolean on) {
        sp.setInvisible(on || sp.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.INVISIBILITY));
    }

    private static void setHidden(MinecraftServer server, UUID id, boolean on) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        if (sp != null) hidden(sp, on);
    }

    private static float yaw(ServerPlayerEntity p) { return p.getYaw(); }
    private static float pitch(ServerPlayerEntity p) { return p.getPitch(); }
    //?}

    //? if >=26.1 {
    /*private static boolean spectate(ServerPlayer p) {
        return p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
    }
    *///?} else {
    private static boolean spectate(ServerPlayerEntity p) {
        return p.changeGameMode(net.minecraft.world.GameMode.SPECTATOR);
    }
    //?}

    // ── 탭리스트에서 숨기기 ───────────────────────────────────────────────────────
    /** 접속한 사람 → 정리까지 남은 틱. 접속 이벤트는 바닐라의 플레이어 정보 발송보다 앞이라, 그 뒤에 제거 패킷을 보내려고 잠깐 기다린다. */
    private static final Map<UUID, Integer> hideQueue = new ConcurrentHashMap<>();

    private static void processHideQueue(MinecraftServer server) {
        for (Map.Entry<UUID, Integer> e : hideQueue.entrySet()) {
            if (e.getValue() > 1) {
                e.setValue(e.getValue() - 1);
                continue;
            }
            hideQueue.remove(e.getKey());
            refreshList(server, e.getKey());
        }
        long now = System.currentTimeMillis();
        List<String> stale = new ArrayList<>();
        for (Pending q : pending.values()) {
            if (now - q.at() > PENDING_TTL_MS) stale.add(q.name());
        }
        for (String n : stale) deny(server, n);
    }

    // 대기자의 플레이어 정보는 바닐라가 접속 순간 모두에게 보낸다 — 그 직후 같은 틱에 "제거" 패킷을 따라 보내 목록에서 빼고, 허용하면 다시 알린다.
    // (대기 중 게임 모드·핑 갱신은 클라이언트가 모르는 플레이어라 무시한다.) 대기자 본인의 목록(자기 항목)은 그대로 둔다.
    //? if >=26.1 {
    /*private static void hideNewPending(MinecraftServer server, ServerPlayer p, UUID id) {
        var pk = new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(List.of(id));
        for (ServerPlayer o : server.getPlayerList().getPlayers()) {
            if (o != p) o.connection.send(pk);
        }
    }

    private static void hidePendingFrom(MinecraftServer server, ServerPlayer to) {
        List<UUID> ids = new ArrayList<>(pending.keySet());
        ids.remove(to.getUUID());
        if (!ids.isEmpty()) to.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(ids));
    }

    private static void refreshList(MinecraftServer server, UUID id) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp == null) return;
        hidePendingFrom(server, sp); // 이미 대기 중인 사람은 이 접속자의 탭리스트에 안 보이게
        if (pending.containsKey(id)) hideNewPending(server, sp, id); // 이 접속자가 대기자면 모두의 탭리스트에서 뺀다(허용하면 다시 보인다)
    }

    private static void reveal(MinecraftServer server, UUID id) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null) server.getPlayerList().broadcastAll(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(sp)));
    }
    *///?} else {
    private static void hideNewPending(MinecraftServer server, ServerPlayerEntity p, UUID id) {
        var pk = new net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket(List.of(id));
        for (ServerPlayerEntity o : server.getPlayerManager().getPlayerList()) {
            if (o != p) o.networkHandler.sendPacket(pk);
        }
    }

    private static void hidePendingFrom(MinecraftServer server, ServerPlayerEntity to) {
        List<UUID> ids = new ArrayList<>(pending.keySet());
        ids.remove(to.getUuid());
        if (!ids.isEmpty()) to.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket(ids));
    }

    private static void refreshList(MinecraftServer server, UUID id) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        if (sp == null) return;
        hidePendingFrom(server, sp); // 이미 대기 중인 사람은 이 접속자의 탭리스트에 안 보이게
        if (pending.containsKey(id)) hideNewPending(server, sp, id); // 이 접속자가 대기자면 모두의 탭리스트에서 뺀다(허용하면 다시 보인다)
    }

    private static void reveal(MinecraftServer server, UUID id) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        if (sp != null) server.getPlayerManager().sendToAll(net.minecraft.network.packet.s2c.play.PlayerListS2CPacket.entryFromPlayer(List.of(sp)));
    }
    //?}

    // ── 대기자 고정(프리징) ───────────────────────────────────────────────────────

    /** 한 번만 부른다(P2PBanManager.registerCommands). 서버가 새로 떠도 이벤트는 그대로 쓰인다. */
    public static void registerTick() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(AdmitGate::tick);
    }

    /** 두 각도의 차(도, 0~180). */
    private static float angleDiff(float a, float b) {
        return Math.abs(((a - b + 540f) % 360f) - 180f);
    }

    private static boolean drifted(double x, double y, double z, float yaw, float pitch, Pending p) {
        double dx = x - p.x(), dy = y - p.y(), dz = z - p.z();
        return dx * dx + dy * dy + dz * dz > 0.0004 || angleDiff(yaw, p.yaw()) > 0.5f || Math.abs(pitch - p.pitch()) > 0.5f;
    }

    // 매 서버 틱 — 관전 모드는 자유비행이라, 대기 중인 사람은 들어온 자리·시점으로 되돌리고 관전 모드와 카메라(다른 개체 따라보기)도 원래대로 둔다.
    // 틱마다 화면을 닫지는 않는다(ESC·채팅창까지 닫혀 버린다). 명령어는 ChatGuard.allowCommand 가 막는다(/gamemode 로 빠져나가지 못하게).
    //? if >=26.1 {
    /*private static void tick(MinecraftServer server) {
        processHideQueue(server);
        if (pending.isEmpty()) return;
        for (Map.Entry<UUID, Pending> e : pending.entrySet()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
            if (sp == null) continue;
            Pending p = e.getValue();
            if (sp.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SPECTATOR) spectate(sp);
            if (!sp.isInvisible()) hidden(sp, true);
            if (sp.getCamera() != sp) sp.setCamera(sp);
            if (drifted(sp.getX(), sp.getY(), sp.getZ(), yaw(sp), pitch(sp), p)) {
                sp.teleportTo((net.minecraft.server.level.ServerLevel) sp.level(), p.x(), p.y(), p.z(), java.util.Set.of(), p.yaw(), p.pitch(), false);
            }
        }
    }
    *///?} else {
    private static void tick(MinecraftServer server) {
        processHideQueue(server);
        if (pending.isEmpty()) return;
        for (Map.Entry<UUID, Pending> e : pending.entrySet()) {
            ServerPlayerEntity sp = server.getPlayerManager().getPlayer(e.getKey());
            if (sp == null) continue;
            Pending p = e.getValue();
            if (sp.interactionManager.getGameMode() != net.minecraft.world.GameMode.SPECTATOR) spectate(sp);
            if (!sp.isInvisible()) hidden(sp, true);
            if (sp.getCameraEntity() != sp) sp.setCameraEntity(sp);
            if (drifted(sp.getX(), sp.getY(), sp.getZ(), yaw(sp), pitch(sp), p)) {
                sp.networkHandler.requestTeleport(p.x(), p.y(), p.z(), p.yaw(), p.pitch());
            }
        }
    }
    //?}

    /** 이 접속자를 대기시켜야 하는가(방장이 켠 방이고, 방장·OP·화이트리스트·예전에 허용한 사람이 아닐 때). 부작용 없음. */
    public static boolean shouldHold(MinecraftServer server, UUID id, String name) {
        if (!KfcudpClient.isRoomActive() || !P2PConfig.isApprovalGate()) return false;
        if (id.equals(KfcudpClient.currentHostUuid())) return false;
        return !(isTrusted(id) || P2POpManager.contains(id.toString())
                || WhiteList.isWhitelisted(id.toString())
                || P2PBanManager.isOpProfile(server, new P2PBanManager.ProfileLookup(id, name)));
    }

    /** 대기 중인 사람의 참여 안내(바닐라 "참여했습니다" + (직결/중계 통신)) — 허용하면 모두에게 보여 주려고 기억해 둔다. */
    private static final Map<UUID, Object> heldJoin = new ConcurrentHashMap<>();

    /**
     * 대기시킬 접속자의 참여 안내를 <b>방장에게만</b> "OO 참여했습니다 (직결 통신) [허용] [내보내기]" 꼴로 보낸다. 다른 사람에게는 허용할 때까지 참여를 알리지 않는다.
     * joinMessage 는 바닐라가 만든 참여 안내(접미사 포함, 에라별 Text/Component) — PlayerJoinMessageMixin 이 넘긴다.
     */
    public static void announceHold(MinecraftServer server, UUID id, String name, Object joinMessage) {
        heldJoin.put(id, joinMessage);
        //? if >=26.1 {
        /*ServerPlayer host = server.getPlayerList().getPlayer(KfcudpClient.currentHostUuid());
        if (host == null) return;
        host.sendSystemMessage(((Component) joinMessage).copy()
                .append(Component.literal(" "))
                .append(Component.translatable("instant-p2p.msg.admit_button").setStyle(runStyle("/admit " + name)))
                .append(Component.literal(" "))
                .append(Component.translatable("instant-p2p.msg.deny_button").setStyle(runStyle("/deny " + name))));
        *///?} else {
        ServerPlayerEntity host = server.getPlayerManager().getPlayer(KfcudpClient.currentHostUuid());
        if (host == null) return;
        host.sendMessage(((Text) joinMessage).copy()
                .append(Text.literal(" "))
                .append(Text.translatable("instant-p2p.msg.admit_button").setStyle(runStyle("/admit " + name)))
                .append(Text.literal(" "))
                .append(Text.translatable("instant-p2p.msg.deny_button").setStyle(runStyle("/deny " + name))));
        //?}
    }

    /** 허용했으니 이제 모두에게 참여를 알린다. */
    private static void broadcastHeldJoin(MinecraftServer server, UUID id) {
        Object msg = heldJoin.remove(id);
        if (msg == null) return;
        // 방장은 대기 중에 이미 같은 줄(+단추)을 봤으므로 방장을 뺀 나머지에게만 알린다
        UUID host = KfcudpClient.currentHostUuid();
        //? if >=26.1 {
        /*for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!sp.getUUID().equals(host)) sp.sendSystemMessage((Component) msg);
        }
        *///?} else {
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            if (!sp.getUuid().equals(host)) sp.sendMessage((Text) msg, false);
        }
        //?}
    }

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

    // ── 방장의 결정 ──────────────────────────────────────────────────────────────

    private static UUID findPending(String name) {
        for (Map.Entry<UUID, Pending> e : pending.entrySet()) {
            if (e.getValue().name().equalsIgnoreCase(name)) return e.getKey();
        }
        return null;
    }

    /** 허용 — 허용 목록에 올리고 방의 게임 모드로 바꿔 들어온 자리로 보낸다. 대기 중인 사람이 없으면 0. */
    public static int admit(MinecraftServer server, String name) {
        UUID id = findPending(name);
        if (id == null) return 0;
        Pending p = pending.remove(id);
        setHidden(server, id, false);
        reveal(server, id); // 탭리스트에 나타난다
        broadcastHeldJoin(server, id);
        synchronized (AdmitGate.class) {
            trusted.put(id.toString().toLowerCase(Locale.ROOT), p.name());
        }
        save();
        String mode = KfcudpClient.getActiveGameMode().name().toLowerCase(Locale.ROOT);
        P2PBanManager.runServerCommand(server, "gamemode " + mode + " " + p.name());
        P2PBanManager.runServerCommand(server, String.format(Locale.ROOT, "execute as %s at @s run tp @s %.2f %.2f %.2f %.2f %.2f", p.name(), p.x(), p.y(), p.z(), p.yaw(), p.pitch()));
        P2PBanManager.overlayByName(server, p.name(), "msg.admitted", "§aThe host admitted you!");
        return 1;
    }

    /** 거절 — 내보낸다. */
    public static int deny(MinecraftServer server, String name) {
        UUID id = findPending(name);
        if (id == null) return 0;
        Pending p = pending.remove(id);
        heldJoin.remove(id);
        P2PBanManager.kickByName(server, p.name(), "msg.admit_denied", "§cThe host did not admit you.");
        return 1;
    }

    /** 허용 목록에서 뺀다(다음에 들어오면 다시 묻는다). 없으면 0. */
    public static int untrust(String name) {
        String hit = null;
        synchronized (AdmitGate.class) {
            for (Map.Entry<String, String> e : trusted.entrySet()) {
                if (e.getValue().equalsIgnoreCase(name)) { hit = e.getKey(); break; }
            }
            if (hit != null) trusted.remove(hit);
        }
        if (hit == null) return 0;
        save();
        return 1;
    }

    public static synchronized List<String> trustedNames() {
        return new ArrayList<>(trusted.values());
    }
}
