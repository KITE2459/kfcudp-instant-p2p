package kfc.udp.client.chatguard;
import kfc.udp.core.moderation.AdmitList;

import kfc.udp.core.chatguard.ChatShield;
import kfc.udp.client.moderation.AdmitGate;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.core.moderation.ReportClient;

import kfc.udp.client.KfcudpClient;

//? if >=26.1 {
/*import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.network.ServerPlayerEntity;
//?}

import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 채팅 도배 방어 — 이 모드로 연 방에서만, 방장(내 PC)이 판정한다. 모두에게 같은 규칙이다(사람을 추측하지 않는다).
 * <ul>
 *   <li><b>도배 킥</b>: 한 사람이 채팅을 1초에 {@value #FLOOD_LIMIT}번(5번) 이상 보내려 하면 바로 내보낸다. 패킷이 도착한 시점에 센다(막힌 시도도 센다).</li>
 *   <li><b>공개 방 쿨타임</b>: 공개 방에서 채팅은 입력하는 순간 바로 나가고, 사람마다 {@value #MIN_GAP_MS}ms 쿨타임이 있다. 쿨타임 안에 보낸 것은 쌓아 두지 않고 <b>전달만 하지 않는다</b> —
 *       서명 채팅은 메시지가 앞 메시지에 이어 서명되어 있어서, 패킷을 처리하지 않고 버리면 다음 채팅의 서명 연결이 끊겨 접속자가 쫓겨난다.
 *       그래서 서명 확인이 끝난 뒤(전달 단계)에서 막는다.</li>
 * </ul>
 * 방장 본인은 대상이 아니다.
 */
public final class ChatGuard {

    public static final int FLOOD_LIMIT = 5;
    public static final long FLOOD_WINDOW_MS = 1000;
    public static final long MIN_GAP_MS = 1000;

    private static final Map<UUID, ArrayDeque<Long>> attempts = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastDelivered = new ConcurrentHashMap<>();

    private ChatGuard() {}

    /** 방장의 서버 — 방장에게 조용히 알릴 때 쓴다(접속 이벤트마다 갱신, KfcudpClient). */
    private static volatile net.minecraft.server.MinecraftServer server;

    public static void noteServer(net.minecraft.server.MinecraftServer s) {
        server = s;
    }

    /** 채팅 패킷 하나가 도착했다 — 최근 1초 안의 시도가 한도에 닿으면 true(내보내야 한다). */
    static boolean flood(UUID id, long now) {
        ArrayDeque<Long> q = attempts.computeIfAbsent(id, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= FLOOD_WINDOW_MS) q.pollFirst();
            q.addLast(now);
            return q.size() >= FLOOD_LIMIT;
        }
    }

    /** 전달해도 되는 채팅인가 — 마지막으로 전달한 지 MIN_GAP_MS 이상 지났을 때만. 전달하면 시각을 기록한다. */
    static boolean allow(UUID id, long now) {
        Long last = lastDelivered.get(id);
        if (last != null && now - last < MIN_GAP_MS) return false;
        lastDelivered.put(id, now);
        return true;
    }

    public static void forget(UUID id) {
        attempts.remove(id);
        lastDelivered.remove(id);
    }

    /** 모두에게 말을 전하는/보내는 명령 — 채팅과 같은 규칙(도배 킥·공개 방 쿨타임·대기 중 금지)을 받는다. 안 그러면 /me 로 우회한다. */
    private static final java.util.Set<String> CHAT_LIKE = java.util.Set.of("me", "msg", "tell", "w", "teammsg", "tm", "say");

    private static boolean isChatLike(String command) {
        String c = command.startsWith("/") ? command.substring(1) : command;
        int sp = c.indexOf(' ');
        String head = (sp < 0 ? c : c.substring(0, sp)).toLowerCase(java.util.Locale.ROOT);
        if (head.startsWith("minecraft:")) head = head.substring("minecraft:".length());
        return CHAT_LIKE.contains(head);
    }

    /** 명령 한 줄에서 사람들에게 보이는 말 부분 — /msg·/tell·/w 는 받는 사람 이름 뒤, 나머지는 명령 이름 뒤. */
    private static String commandText(String command) {
        String c = command.startsWith("/") ? command.substring(1) : command;
        String[] parts = c.split(" ", 3);
        String head = parts[0].toLowerCase(java.util.Locale.ROOT);
        if (head.startsWith("minecraft:")) head = head.substring("minecraft:".length());
        boolean toPlayer = head.equals("msg") || head.equals("tell") || head.equals("w");
        if (toPlayer) return parts.length > 2 ? parts[2] : "";
        return c.contains(" ") ? c.substring(c.indexOf(' ') + 1) : "";
    }

    /** 실시간 보호 규칙(ChatShield)에 걸리는 말이면 그 분류, 아니면 null — 방장·대기 중인 사람(어차피 채팅 불가)·이 모드의 방이 아닌 곳은 보지 않는다. */
    static String shieldHit(UUID id, String text) {
        return applies(id) && !AdmitList.isPending(id) ? ChatShield.check(text) : null;
    }

    /** 이 방(이 모드로 연 방)에서 검사할 대상인가 — 방장은 제외. */
    private static boolean applies(UUID id) {
        return KfcudpClient.isRoomActive() && !id.equals(KfcudpClient.currentHostUuid());
    }

    //? if >=26.1 {
    /*// 채팅 패킷이 도착했다 — 도배면 내보내고 true(패킷을 더 처리하지 않는다).
    public static boolean onPacket(ServerPlayer p) {
        UUID id = p.getUUID();
        if (!applies(id) || !flood(id, System.currentTimeMillis())) return false;
        forget(id);
        P2PBanManager.kickFb(p, "msg.chat_flood", "§cYou were removed for sending chat messages too fast.");
        return true;
    }

    // 채팅을 다른 사람에게 전달해도 되는가(공개 방 속도 제한). 안 되면 보낸 사람에게만 안내한다.
    public static boolean allowCommand(ServerPlayer p, String command) {
        if (AdmitList.isPending(p.getUUID())) { // 대기 중에는 명령어를 쓸 수 없다(/gamemode 로 관전을 풀지 못하게)
            P2PBanManager.overlayFb(p, "msg.cmd_pending", "§eYou can use commands once the host admits you.");
            return false;
        }
        if (!isChatLike(command)) return true;
        UUID id = p.getUUID();
        if (applies(id) && flood(id, System.currentTimeMillis())) { // 채팅 도배와 같이 센다
            forget(id);
            P2PBanManager.kickFb(p, "msg.chat_flood", "§cYou were removed for sending chat messages too fast.");
            return false;
        }
        String hit = shieldHit(id, commandText(command));
        if (hit != null) { // 보호 규칙에 걸린 명령(/msg 등)도 전달하지 않는다 — 서명 증거가 없어 서버에는 제출하지 않는다
            shieldDrop(p, hit, null);
            return false;
        }
        return allowDelivery(p);
    }

    // 채팅 한 줄(서명 확인이 끝난 뒤, 전달 직전) — 보호 규칙에 걸리면 전달하지 않는다. 아니면 대기·쿨타임 규칙으로.
    public static boolean allowChat(ServerPlayer p, String text, Object message) {
        String hit = shieldHit(p.getUUID(), text);
        if (hit != null) {
            shieldDrop(p, hit, message);
            return false;
        }
        return allowDelivery(p);
    }

    // 보낸 사람에게 이유를 알리고, 방장에게 조용히 알리고, 서명 증거를 서버에 제출한다(서버가 같은 규칙으로 다시 확인해 임시 제한을 건다).
    private static void shieldDrop(ServerPlayer p, String hit, Object message) {
        boolean child = ChatShield.CHILD.equals(hit);
        P2PBanManager.overlayFb(p, child ? "msg.shield_child" : "msg.shield_illegal",
                child ? "§cThis message was not delivered (child-safety rule)." : "§cThis message was not delivered (illegal/scam rule).");
        P2PBanManager.tellHostFb(server, child ? "msg.shield_host_child" : "msg.shield_host_illegal",
                child ? "§7[Safety] Did not deliver a message from %s (child safety)" : "§7[Safety] Did not deliver a message from %s (illegal/scam)",
                P2PBanManager.profileName(p.getGameProfile()));
        ReportClient.submitShield(p.getUUID(), message, p.getGameProfile());
    }

    public static boolean allowDelivery(ServerPlayer p) {
        UUID id = p.getUUID();
        if (AdmitList.isPending(id)) { // 방장이 허용하기 전에는 채팅할 수 없다
            P2PBanManager.overlayFb(p, "msg.chat_pending", "§eYou can chat once the host admits you.");
            return false;
        }
        if (!applies(id) || !KfcudpClient.isActivePublicRoom() || allow(id, System.currentTimeMillis())) return true;
        P2PBanManager.overlayFb(p, "msg.chat_slow", "§eYou can send one chat message per second here.");
        return false;
    }
    *///?} else {
    /** 채팅 패킷이 도착했다 — 도배면 내보내고 true(패킷을 더 처리하지 않는다). */
    public static boolean onPacket(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        if (!applies(id) || !flood(id, System.currentTimeMillis())) return false;
        forget(id);
        P2PBanManager.kickFb(p, "msg.chat_flood", "§cYou were removed for sending chat messages too fast.");
        return true;
    }

    /** 채팅을 다른 사람에게 전달해도 되는가(공개 방 속도 제한). 안 되면 보낸 사람에게만 안내한다. */
    public static boolean allowCommand(ServerPlayerEntity p, String command) {
        if (AdmitList.isPending(p.getUuid())) { // 대기 중에는 명령어를 쓸 수 없다(/gamemode 로 관전을 풀지 못하게)
            P2PBanManager.overlayFb(p, "msg.cmd_pending", "§eYou can use commands once the host admits you.");
            return false;
        }
        if (!isChatLike(command)) return true;
        UUID id = p.getUuid();
        if (applies(id) && flood(id, System.currentTimeMillis())) { // 채팅 도배와 같이 센다
            forget(id);
            P2PBanManager.kickFb(p, "msg.chat_flood", "§cYou were removed for sending chat messages too fast.");
            return false;
        }
        String hit = shieldHit(id, commandText(command));
        if (hit != null) { // 보호 규칙에 걸린 명령(/msg 등)도 전달하지 않는다 — 서명 증거가 없어 서버에는 제출하지 않는다
            shieldDrop(p, hit, null);
            return false;
        }
        return allowDelivery(p);
    }

    /** 채팅 한 줄(서명 확인이 끝난 뒤, 전달 직전) — 보호 규칙에 걸리면 전달하지 않는다. 아니면 대기·쿨타임 규칙으로. */
    public static boolean allowChat(ServerPlayerEntity p, String text, Object message) {
        String hit = shieldHit(p.getUuid(), text);
        if (hit != null) {
            shieldDrop(p, hit, message);
            return false;
        }
        return allowDelivery(p);
    }

    /** 보낸 사람에게 이유를 알리고, 방장에게 조용히 알리고, 서명 증거를 서버에 제출한다(서버가 같은 규칙으로 다시 확인해 임시 제한을 건다). */
    private static void shieldDrop(ServerPlayerEntity p, String hit, Object message) {
        boolean child = ChatShield.CHILD.equals(hit);
        P2PBanManager.overlayFb(p, child ? "msg.shield_child" : "msg.shield_illegal",
                child ? "§cThis message was not delivered (child-safety rule)." : "§cThis message was not delivered (illegal/scam rule).");
        P2PBanManager.tellHostFb(server, child ? "msg.shield_host_child" : "msg.shield_host_illegal",
                child ? "§7[Safety] Did not deliver a message from %s (child safety)" : "§7[Safety] Did not deliver a message from %s (illegal/scam)",
                P2PBanManager.profileName(p.getGameProfile()));
        ReportClient.submitShield(p.getUuid(), message, p.getGameProfile());
    }

    public static boolean allowDelivery(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        if (AdmitList.isPending(id)) { // 방장이 허용하기 전에는 채팅할 수 없다
            P2PBanManager.overlayFb(p, "msg.chat_pending", "§eYou can chat once the host admits you.");
            return false;
        }
        if (!applies(id) || !KfcudpClient.isActivePublicRoom() || allow(id, System.currentTimeMillis())) return true;
        P2PBanManager.overlayFb(p, "msg.chat_slow", "§eYou can send one chat message per second here.");
        return false;
    }
    //?}
}
