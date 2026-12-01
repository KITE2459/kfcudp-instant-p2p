package kfc.udp.core.moderation;

import static kfc.udp.core.moderation.ExpelList.holders;
import static kfc.udp.core.moderation.ExpelList.isExpelled;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.game.ModerationServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 등급자의 추방·해제·1회 강퇴 — 방장(서버) 쪽에서 요청을 검사하고 실행한다. 마인크래프트를 모른다.
 * 패킷 수신·등록은 클라이언트의 {@code ExpelManager} 가 한다. 호출은 서버 스레드에서만.
 */
public final class ExpelFlow {

    public static final int ACTION_EXPEL = 0;
    public static final int ACTION_READMIT = 1;
    public static final int ACTION_KICK = 2;
    /** 방 상태를 다시 보내 달라 — 등급과 무관. */
    public static final int ACTION_REQUEST_STATE = 3;
    /** 방장은 등급과 무관하게 최상위. */
    public static final int HOST_PRIORITY = 4;

    private static final long STATE_REPLY_GAP_MS = 2_000;
    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-expel");

    /** 등급·방 상태 — 게임 쪽이 알려 주는 것. */
    public interface Room {
        boolean roomActive();

        /** 이 계정의 등급(0 = 없음, 1 = 방송인, 2 이상 = 서포터·개발자). */
        int priority(UUID id);

        /** 방송인(1)에게 이 방에서 권한이 있는가(방송 허용 + 채널 일치). */
        boolean streamerEntitled(UUID id);

        /** 방 상태를 접속자 전원에게 다시 보낸다. */
        void broadcastRoomState();
    }

    private final ModerationServer server;
    private final Room room;
    private long lastStateBroadcast;

    public ExpelFlow(ModerationServer server, Room room) {
        this.server = server;
        this.room = room;
    }

    /** 접속자의 요청 — 등급 검사 후 실행. */
    public void handleRequest(GamePlayer sender, int action, UUID target) {
        // 방 상태 요청은 등급과 무관하다 — 누구나 자기 화면을 맞추려고 보낼 수 있다
        if (action == ACTION_REQUEST_STATE) {
            if (!room.roomActive()) return; // 이 모드의 방이 아니면(바닐라 LAN) 답할 방 상태가 없다
            // 아무 접속자나 보낼 수 있어서, 쏟아지면 방 전원에게 같은 패킷을 계속 되뿌리게 된다 — 2초에 한 번만
            long now = System.currentTimeMillis();
            if (now - lastStateBroadcast < STATE_REPLY_GAP_MS) return;
            lastStateBroadcast = now;
            room.broadcastRoomState();
            return;
        }
        // 내 등급이 상대보다 "엄격히" 높아야 한다 — 동급끼리 서로 추방하는 것도 막고, 등급 0 은 자동으로 걸러진다
        int senderPriority = server.isHost(sender.id(), sender.name()) ? HOST_PRIORITY : room.priority(sender.id());
        if (senderPriority <= room.priority(target)) return;
        // 방송인(1)의 추방·강퇴는 방송 허용 + 스트리머 채널 일치일 때만. 해제는 막지 않는다 — 허용을 중간에 껐다고 영영 못 풀면 안 된다
        if (action != ACTION_READMIT && senderPriority == 1 && !room.streamerEntitled(sender.id())) return;
        dispatch(sender.id(), action, target);
    }

    /** 등급 검사를 통과한(또는 방장 본인의) 요청을 실행한다. */
    public void dispatch(UUID sender, int action, UUID target) {
        switch (action) {
            case ACTION_EXPEL -> expel(sender, target);
            case ACTION_READMIT -> readmit(sender, target);
            case ACTION_KICK -> kick(sender, target);
            default -> { }
        }
    }

    /** 나가는 사람이 걸어 둔 추방은 풀린다. */
    public void onLeave(UUID leaving) {
        for (UUID target : List.copyOf(holders.keySet())) readmit(leaving, target);
    }

    private void expel(UUID expeller, UUID targetId) {
        GamePlayer target = server.player(targetId).orElse(null);
        if (target != null && server.isHost(target.id(), target.name())) return;
        boolean already = isExpelled(targetId);
        holders.computeIfAbsent(targetId, k -> ConcurrentHashMap.newKeySet()).add(expeller);
        if (already || target == null) return;
        server.kickNaming(target, "instant-p2p.msg.expelled_by", expeller);
        LOG.info("[expel] {} expelled by {}", targetId, expeller);
    }

    private void readmit(UUID expeller, UUID targetId) {
        Set<UUID> h = holders.get(targetId);
        if (h == null) return;
        h.remove(expeller);
        if (!h.isEmpty()) return; // 다른 차단자가 아직 남아 있다
        holders.remove(targetId);
        LOG.info("[expel] {} readmitted", targetId);
    }

    /** 추방과 달리 아무것도 남기지 않는 1회 강퇴 — 재입장은 막지 않는다. 방장은 대상이 아니다. */
    private void kick(UUID kicker, UUID targetId) {
        GamePlayer target = server.player(targetId).orElse(null);
        if (target == null || server.isHost(target.id(), target.name())) return;
        server.kickNaming(target, "instant-p2p.msg.kicked_by", kicker);
        LOG.info("[expel] {} kicked by {}", targetId, kicker);
    }
}
