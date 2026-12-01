package kfc.udp.core.moderation;

import static kfc.udp.core.moderation.AdmitList.NAME;
import static kfc.udp.core.moderation.AdmitList.PENDING_TTL_MS;
import static kfc.udp.core.moderation.AdmitList.drifted;
import static kfc.udp.core.moderation.AdmitList.findPending;
import static kfc.udp.core.moderation.AdmitList.isTrusted;
import static kfc.udp.core.moderation.AdmitList.pending;
import static kfc.udp.core.moderation.AdmitList.save;
import static kfc.udp.core.moderation.AdmitList.trusted;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.game.GameServer;
import kfc.udp.core.game.RoomContext;

/**
 * 입장 허용의 게임 쪽 흐름(접속·퇴장·허용·거절·틱 고정·탭 목록·대기 시간 초과·참여 안내) — game-api 포트 위에 쓰여서 마인크래프트 타입도 버전 분기도 없다.
 * 게임과의 연결은 클라이언트의 {@code AdmitGate}(어댑터)가 한다. 데이터(허용 목록·대기자)는 {@link AdmitList}.
 * 시험은 {@code AdmitFlowTest}(가짜 서버)로 게임 없이 돈다.
 */
public final class AdmitFlow {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("instant-p2p");

    private final GameServer server;
    private final RoomContext room;

    /** 접속한 사람 → 탭 목록 정리까지 남은 틱 — 바닐라가 플레이어 정보를 다 보낸 뒤에 제거 패킷을 보내려고 잠깐 기다린다. */
    private final Map<UUID, Integer> hideQueue = new ConcurrentHashMap<>();
    /** 대기 중인 사람의 참여 안내 — 허용하면 모두에게 보여 주려고 기억해 둔다. */
    private final Map<UUID, Object> heldJoin = new ConcurrentHashMap<>();

    public AdmitFlow(GameServer server, RoomContext room) {
        this.server = server;
        this.room = room;
    }

    // ── 접속·퇴장 ────────────────────────────────────────────────────────────────

    /** 이 접속자를 대기시켜야 하는가 — 방이 열려 있고 확인이 켜져 있고, 방장·허용한 사람·OP·화이트리스트가 아닐 때. 부작용 없음. */
    public boolean shouldHold(UUID id, String name) {
        if (!room.roomActive() || !room.approvalGate()) return false;
        if (id.equals(room.hostUuid())) return false;
        return !(isTrusted(id) || OpList.contains(id.toString()) || WhiteList.isWhitelisted(id.toString()) || server.isOperator(id, name));
    }

    public void onJoin(GamePlayer p) {
        UUID id = p.id();
        String name = p.name();
        hideQueue.put(id, 2);
        if (!shouldHold(id, name)) return;
        if (!NAME.matcher(name).matches()) { // 이름으로 명령을 만들므로, 이상한 이름은 들이지 않는다
            server.kick(p, "msg.admit_denied", "§cThe host did not admit you.");
            return;
        }
        pending.put(id, new AdmitList.Pending(name, p.x(), p.y(), p.z(), p.yaw(), p.pitch(), System.currentTimeMillis()));
        p.setHidden(true);
        boolean ok = p.setSpectator();
        LOG.info("[admit] holding a joiner in spectator (changed={})", ok); // 이름은 남기지 않는다
        // 접속 직후엔 바닐라가 게임 모드를 마저 정리하는 중일 수 있어, 그 틱이 끝난 뒤 한 번 더 관전으로 못 박는다(그 사이 허용·퇴장했으면 건너뛴다)
        server.execute(() -> {
            if (pending.containsKey(id)) p.setSpectator();
        });
        server.overlay(p, "msg.admit_wait", "§eYou are watching until the host admits you.");
    }

    /** 대기 중에 나갔다 — 투명과 게임 모드를 되돌린다(플레이어 데이터가 저장되기 전에 부른다). */
    public void onLeave(UUID id) {
        AdmitList.Pending p = pending.remove(id);
        heldJoin.remove(id);
        if (p != null) {
            setHidden(id, false);
            restoreMode(p.name());
        }
    }

    /** 방이 닫힌다 — 모든 대기자를 되돌린다. */
    public void reset() {
        for (Map.Entry<UUID, AdmitList.Pending> e : pending.entrySet()) {
            setHidden(e.getKey(), false);
            restoreMode(e.getValue().name());
        }
        pending.clear();
        heldJoin.clear();
    }

    /** 대기 중인 사람의 참여 안내를 방장에게만 보낸다(다른 사람에게는 허용할 때까지 알리지 않는다). */
    public void announceHold(UUID id, String name, Object joinMessage) {
        heldJoin.put(id, joinMessage);
        server.player(room.hostUuid()).ifPresent(host -> server.sendHoldNotice(host, joinMessage, name));
    }

    // ── 방장의 결정 ──────────────────────────────────────────────────────────────

    /** 허용 — 허용 목록에 올리고 방의 게임 모드로 바꿔 들어온 자리로 보낸다. 대기 중인 사람이 없으면 0. */
    public int admit(String name) {
        UUID id = findPending(name);
        if (id == null) return 0;
        AdmitList.Pending p = pending.remove(id);
        setHidden(id, false);
        server.addToTabListForAll(id);
        broadcastHeldJoin(id);
        synchronized (AdmitList.class) {
            trusted.put(id.toString().toLowerCase(Locale.ROOT), p.name());
        }
        save();
        restoreMode(p.name());
        server.runCommand(String.format(Locale.ROOT, "execute as %s at @s run tp @s %.2f %.2f %.2f %.2f %.2f",
                p.name(), p.x(), p.y(), p.z(), p.yaw(), p.pitch()));
        server.overlayByName(p.name(), "msg.admitted", "§aThe host admitted you!");
        return 1;
    }

    /** 거절 — 내보낸다. */
    public int deny(String name) {
        UUID id = findPending(name);
        if (id == null) return 0;
        AdmitList.Pending p = pending.remove(id);
        heldJoin.remove(id);
        server.kickByName(p.name(), "msg.admit_denied", "§cThe host did not admit you.");
        return 1;
    }

    // ── 매 서버 틱 ───────────────────────────────────────────────────────────────

    /** 대기자를 들어온 자리·시점에 고정하고, 탭 목록 정리와 대기 시간 초과를 처리한다. */
    public void tick() {
        processHideQueue();
        if (pending.isEmpty()) return;
        for (Map.Entry<UUID, AdmitList.Pending> e : pending.entrySet()) {
            GamePlayer sp = server.player(e.getKey()).orElse(null);
            if (sp == null) continue;
            AdmitList.Pending p = e.getValue();
            if (!sp.isSpectator()) sp.setSpectator();
            if (!sp.isInvisible()) sp.setHidden(true);
            if (!sp.cameraIsSelf()) sp.resetCamera();
            if (drifted(sp.x(), sp.y(), sp.z(), sp.yaw(), sp.pitch(), p)) sp.teleport(p.x(), p.y(), p.z(), p.yaw(), p.pitch());
        }
    }

    private void processHideQueue() {
        for (Map.Entry<UUID, Integer> e : hideQueue.entrySet()) {
            if (e.getValue() > 1) {
                e.setValue(e.getValue() - 1);
                continue;
            }
            hideQueue.remove(e.getKey());
            refreshList(e.getKey());
        }
        long now = System.currentTimeMillis();
        List<String> stale = new ArrayList<>();
        for (AdmitList.Pending q : pending.values()) {
            if (now - q.at() > PENDING_TTL_MS) stale.add(q.name());
        }
        for (String n : stale) deny(n);
    }

    // ── 도우미 ───────────────────────────────────────────────────────────────────

    private void refreshList(UUID id) {
        GamePlayer sp = server.player(id).orElse(null);
        if (sp == null) return;
        // 이미 대기 중인 사람은 이 접속자의 탭 목록에 안 보이게
        List<UUID> ids = new ArrayList<>(pending.keySet());
        ids.remove(id);
        if (!ids.isEmpty()) server.removeFromTabList(sp, ids);
        // 이 접속자가 대기자면 다른 모두의 탭 목록에서 뺀다(허용하면 다시 보인다)
        if (pending.containsKey(id)) {
            for (GamePlayer o : server.players()) {
                if (!o.id().equals(id)) server.removeFromTabList(o, List.of(id));
            }
        }
    }

    private void broadcastHeldJoin(UUID id) {
        Object msg = heldJoin.remove(id);
        if (msg == null) return;
        UUID host = room.hostUuid(); // 방장은 대기 중에 이미 같은 줄을 봤으므로 나머지에게만 알린다
        for (GamePlayer sp : server.players()) {
            if (!sp.id().equals(host)) sp.sendChat(msg);
        }
    }

    private void setHidden(UUID id, boolean on) {
        server.player(id).ifPresent(sp -> sp.setHidden(on));
    }

    private void restoreMode(String name) {
        server.runCommand("gamemode " + room.activeGameMode().toLowerCase(Locale.ROOT) + " " + name);
    }
}
