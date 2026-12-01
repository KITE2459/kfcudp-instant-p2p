package kfc.udp.client.room;
import kfc.udp.core.room.Roles;

import kfc.udp.client.moderation.ExpelManager;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.core.config.P2PConfig;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//? if >=26.1 {
/*import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
//?}

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 방 안에서 통용되는 등급 — <b>방장이 자기 {@link Roles} 사본으로 계산해 접속자에게 내려보낸 값</b>이다.
 * <p>
 * <b>왜 필요한가</b> — roles.json은 방장이 방을 열 때와 접속자가 들어올 때 각자 따로 받아온다
 * ({@code QuicBridge.startHost}/{@code start}의 {@link Roles#refreshAsync()}). 그 사이에 roles.json이
 * 바뀌면 두 사본이 어긋나는데, 실제 효력은 전부 방장 쪽에서 판정한다:
 * <ul>
 *   <li>{@code P2PBanManager.checkCanJoin} — 정원 무시 입장 허용</li>
 *   <li>{@code ExpelManager.handleRequest} — 강퇴·추방 수락 여부</li>
 * </ul>
 * 그래서 접속자가 자기 사본으로 화면을 그리면 "⚡가 보이는데 눌러도 아무 일이 안 남"(접속자 쪽이 더
 * 새로움), 반대로 "방장은 수락할 생각인데 {@code ExpelManager.sendMarker}가 조기 return해서 요청 자체가
 * 안 나감"(접속자 쪽이 더 낡음)이 생긴다. 판정하는 쪽과 그리는 쪽이 같은 값을 보게 만드는 게 이 클래스다.
 * <p>
 * <b>전달 방법</b> — 전용 패킷 {@link P2PNet.RoomState}로 보낸다(예전엔 숨은 채팅 마커였는데
 * 위조가 가능해서 옮겼다 — P2PNet 클래스 주석 참고). 등급 목록에는 <b>접속 중인 등급자만</b> 담아
 * 보통 0~3명이고, 등급 0은 아예 안 싣고 목록에 없으면 0으로 본다. 같은 패킷에 정원·방장 UUID·방송
 * 허용도 함께 실려서, 접속자가 방 상태를 한 번에 받는다.
 * <p>
 * <b>방장은 이 값을 쓰지 않는다</b> — 방장이 곧 판정 주체라 자기 {@link Roles}를 그대로 봐야 한다
 * ({@link #rankOrNull}의 isRoomActive 분기). 안 그러면 방장이 자기가 뿌린 값을 다시 읽어서, 나중에
 * {@link Roles}가 새로 갱신돼도 첫 스냅샷에 머물러 버린다.
 */
public final class RoomRoles {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-roles");

    /** 방장이 알려준 등급 — uuid → 1~3. 등급 0은 안 실려오므로 키가 없으면 0이다. */
    private static volatile Map<UUID, Integer> ranks = Map.of();
    /** 마커를 한 번이라도 받았는지. 등급자가 아무도 없는 방(빈 목록)과 "아직 못 받음"을 구분해야 한다 —
     * 못 받았으면 로컬 {@link Roles}로 폴백해야 하고, 빈 목록이면 전원 0으로 확정해야 한다. */
    private static volatile boolean received = false;

    private RoomRoles() {}

    /**
     * 방장이 알려준 등급, 또는 <b>아직 모르면 null</b>(로컬 {@link Roles}를 쓰라는 뜻).
     * {@code DevBadge.roleSuffix}가 이걸 먼저 보고, null일 때만 로컬 사본으로 넘어간다.
     */
    public static Integer rankOrNull(UUID id) {
        // 방장은 판정 주체라 항상 자기 사본을 쓴다(클래스 주석 참고).
        if (id == null || !received || kfc.udp.client.KfcudpClient.isRoomActive()) return null;
        Integer r = ranks.get(id);
        return r == null ? 0 : r;
    }

    /** 접속이 끊기면 다음 방에서 남의 등급을 물려쓰지 않게 비운다. */
    public static void clear() {
        ranks = Map.of();
        received = false;
    }

    // ── 접속자 쪽: 마커를 채팅에 안 띄우고 가로채 저장 ───────────────────────────

    /** KfcudpClient.onInitializeClient에서 ExpelManager.register()와 함께 1회 부른다. */
    public static void register() {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
                P2PNet.RoomState.ID, (payload, context) -> apply(payload));
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        // 방장이 아는 최신 모드 버전 — 새 버전 알림의 계기(UpdateNotifier). 서명된 매니페스트는 내가 서버에서 직접 확인한다.
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
                P2PNet.UpdateHint.ID, (payload, context) -> kfc.udp.client.update.UpdateNotifier.onHostHint(payload.latest()));

        // 방장 쪽: 접속자 구성이 바뀌었으니 전원에게 새로 뿌린다. 목록이 "접속 중인 등급자"라서
        // 새로 들어온 사람을 기존 접속자들도 알아야 한다. roles.json 새로고침은 이 시점이 아니라
        // 더 앞(LOGIN, ensureFreshForLogin)에서 이미 끝나 있다.
        // 접속자 쪽: 접속이 끝난 순간 방장에게 방 상태를 직접 요청한다.
        // <b>방장이 ServerPlayConnectionEvents.JOIN에서 먼저 보내는 것만으로는 안 됐다</b> — 그
        // 시점엔 아직 커스텀 페이로드가 접속자에게 확실히 전달되지 않아서, 정원 표기·방장 배지·
        // 스트리머 보호 표시가 "방 설정을 한 번 바꿀 때까지" 안 떴다(설정 변경 경로는 server.execute
        // 를 거쳐 한참 뒤에 보내므로 됐다). 요청은 접속자가 보내는 거라 그 경쟁을 아예 안 탄다.
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                        new P2PNet.Moderation(P2PNet.ACTION_REQUEST_STATE, new UUID(0L, 0L))));

        // 방장 쪽: 접속자 구성이 바뀌었으니 기존 접속자들에게도 새로 뿌린다(목록이 "접속 중인
        // 등급자"라서 새로 들어온 사람을 기존 접속자도 알아야 한다). 한 틱 미뤄 보낸다.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (kfc.udp.client.KfcudpClient.isRoomActive()) server.execute(() -> broadcast(server));
        });
    }

    /** LOGIN 직전 새로고침을 얼마까지 기다릴지 — 시그널링 서버는 같은 배포라 보통 수십 ms면
     * 끝난다. 넘으면 캐시값으로 진행하고 뒤늦게 도착한 값으로 다시 맞춘다. */
    private static final long LOGIN_REFRESH_TIMEOUT_MS = 700;
    private static long lastLoginRefresh;

    /**
     * 방장이 접속 요청(LOGIN)을 처리하기 <b>직전에</b> roles.json을 최신으로 맞춘다 —
     * {@code P2PBanManager.checkCanJoin}이 부른다.
     * <p>
     * 이게 없으면 새로고침이 비동기라 LOGIN 판정(정원 무시 입장 허용)과 그 순간 계산돼 캐시되는
     * 탭 목록 배지가 낡은 값으로 굳는다 — 방을 연 뒤 roles.json에서 등급을 뺏긴 사람이 첫 접속엔
     * 그대로 개발자로 보이고, 두 번째 접속부터야 맞게 보이던 원인이다.
     */
    public static void ensureFreshForLogin(MinecraftServer server) {
        if (!kfc.udp.client.KfcudpClient.isRoomActive()) return;
        long now = System.currentTimeMillis();
        if (now - lastLoginRefresh < 5_000) { // 접속이 연달아 와도 서버 스레드를 매번 붙들지 않는다(5초 안의 값은 충분히 새롭다) — 등급 목록은 그래도 바로 뿌린다
            broadcast(server);
            return;
        }
        lastLoginRefresh = now;
        Roles.refreshBlocking(LOGIN_REFRESH_TIMEOUT_MS, () -> server.execute(() -> {
            broadcast(server);
            // 탭 목록 이름은 접속 시점에 한 번만 계산돼 전송되므로(DevBadgeMixin 주석) 등급이
            // 바뀌면 다시 보내야 옛 배지가 안 남는다.
            kfc.udp.client.KfcudpClient.kfcudp$refreshTabList(server);
        }));
    }

    private static void apply(P2PNet.RoomState state) {
        ranks = state.ranks();
        received = true;
        // 정원·방장 UUID·방송 허용도 같은 패킷에 실려 온다 — 예전엔 kfcudp:capacity: 마커가 따로
        // 날아와서 도착 순서를 신경 써야 했다.
        kfc.udp.client.KfcudpClient.applyGuestRoomState(state.maxPlayers(), state.hostUuid(), state.allowBroadcast(), state.streamerChannel());
        // 접속마다 여러 번 오는 값이라 INFO로 찍으면 로그만 지저분해진다 — roles.json이 실제로
        // 바뀌었는지는 Roles의 "[roles] updated"가 알려주므로 여기선 DEBUG로 남긴다.
        LOG.debug("[roles] room state from host: max={} ranks={}", state.maxPlayers(), ranks);
    }

    // ── 방장 쪽: 목록을 만들어 접속자 전원에게 뿌린다 ────────────────────────────

    /** 등급 0은 목록에 넣지 않는다 — 받는 쪽은 키가 없으면 0으로 읽는다({@link #rankOrNull}). */
    private static Map<UUID, Integer> rankMap(java.util.List<UUID> online) {
        Map<UUID, Integer> out = new LinkedHashMap<>();
        for (UUID id : online) {
            if (!kfc.udp.client.DevBadge.viaTunnelOrHost(id)) continue; // LAN 으로 직접 들어온 사람의 등급은 접속자들에게 알리지 않는다
            int rank = ExpelManager.priority(id); // 방장이므로 자기 Roles 사본으로 계산된다
            if (rank > 0) out.put(id, rank);
        }
        return out;
    }

    private static P2PNet.RoomState state(java.util.List<UUID> online) {
        return new P2PNet.RoomState(
                kfc.udp.client.KfcudpClient.getActiveMaxPlayers(),
                java.util.Objects.requireNonNullElse(kfc.udp.client.KfcudpClient.currentHostUuid(), new UUID(0L, 0L)), // 방이 없을 땐 null — 인코딩이 NPE 로 접속자를 끊었다
                P2PConfig.isAllowBroadcast(),
                P2PConfig.getStreamerChannel(),
                rankMap(online));
    }

    // 방장이 아는 최신 모드 버전을 접속자에게 알린다(새 버전 알림의 계기). 이 패킷 종류를 모르는 옛 모드에는 보내지 않는다.
    //? if >=26.1 {
    /*public static void broadcastUpdateHint(MinecraftServer server) {
        if (!kfc.udp.client.KfcudpClient.isRoomActive()) return;
        String latest = kfc.udp.core.signaling.ModVersionCheck.latestVersion();
        if (latest.isEmpty()) return;
        P2PNet.UpdateHint hint = new P2PNet.UpdateHint(latest);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (P2PBanManager.isHost(server, sp)) continue;
            if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(sp, P2PNet.UpdateHint.ID)) {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(sp, hint);
            }
        }
    }

    public static void broadcast(MinecraftServer server) {
        if (!kfc.udp.client.KfcudpClient.isRoomActive()) return; // 이 모드의 방이 아니면(바닐라 LAN) 아무것도 보내지 않는다
        java.util.List<UUID> online = new java.util.ArrayList<>();
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            online.add(P2PBanManager.profileId(sp.getGameProfile()));
        }
        P2PNet.RoomState state = state(online);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            // 방장은 이 값을 쓰지 않으니(rankOrNull의 isRoomActive 분기) 보낼 필요도 없다.
            if (P2PBanManager.isHost(server, sp)) continue;
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(sp, state);
        }
    }
    *///?} else {
    public static void broadcastUpdateHint(MinecraftServer server) {
        if (!kfc.udp.client.KfcudpClient.isRoomActive()) return;
        String latest = kfc.udp.core.signaling.ModVersionCheck.latestVersion();
        if (latest.isEmpty()) return;
        P2PNet.UpdateHint hint = new P2PNet.UpdateHint(latest);
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            if (P2PBanManager.isHost(server, sp)) continue;
            if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(sp, P2PNet.UpdateHint.ID)) {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(sp, hint);
            }
        }
    }

    public static void broadcast(MinecraftServer server) {
        if (!kfc.udp.client.KfcudpClient.isRoomActive()) return; // 이 모드의 방이 아니면(바닐라 LAN) 아무것도 보내지 않는다
        java.util.List<UUID> online = new java.util.ArrayList<>();
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            online.add(P2PBanManager.profileId(sp.getGameProfile()));
        }
        P2PNet.RoomState state = state(online);
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            // 방장은 이 값을 쓰지 않으니(rankOrNull의 isRoomActive 분기) 보낼 필요도 없다.
            if (P2PBanManager.isHost(server, sp)) continue;
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(sp, state);
        }
    }
    //?}
}
