package kfc.udp.core.chatguard;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.game.GameServer;
import kfc.udp.core.moderation.AdmitList;

/** 방장 쪽 채팅 관문 — 도배·공개 방 속도 제한·보호 규칙(ChatShield)·관전 대기자 제한. 대상은 이 모드로 연 방의 접속자(방장 제외). */
public final class ChatGate {

    public static final int FLOOD_LIMIT = 5;
    public static final long FLOOD_WINDOW_MS = 1000;
    public static final long MIN_GAP_MS = 1000;

    private static final Map<UUID, ArrayDeque<Long>> attempts = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastDelivered = new ConcurrentHashMap<>();
    private static final Set<String> CHAT_LIKE = Set.of("me", "msg", "tell", "w", "teammsg", "tm", "say");

    public interface Room {
        boolean roomActive();

        boolean publicRoom();

        UUID hostUuid();

        /** 방장에게만 알린다. */
        void tellHost(String key, String fallback, String name);

        /** 보호 규칙에 걸린 서명 채팅을 서버에 낸다({@code message} 는 게임의 서명 메시지, 없으면 null). */
        void reportShield(GamePlayer p, Object message);
    }

    private final GameServer server;
    private final Room room;

    public ChatGate(GameServer server, Room room) {
        this.server = server;
        this.room = room;
    }

    /** 채팅 패킷이 도착했다 — 도배면 내보내고 true(패킷을 더 처리하지 않는다). */
    public boolean onPacket(GamePlayer p) {
        return onPacket(p, System.currentTimeMillis());
    }

    boolean onPacket(GamePlayer p, long now) {
        if (!applies(p.id()) || !flood(p.id(), now)) return false;
        forget(p.id());
        server.kick(p, "msg.chat_flood", "§cYou were removed for sending chat messages too fast.");
        return true;
    }

    public boolean allowCommand(GamePlayer p, String command) {
        if (AdmitList.isPending(p.id())) { // 대기 중에는 명령어를 쓸 수 없다(/gamemode 로 관전을 풀지 못하게)
            server.overlay(p, "msg.cmd_pending", "§eYou can use commands once the host admits you.");
            return false;
        }
        if (!isChatLike(command)) return true;
        if (onPacket(p)) return false; // 채팅 도배와 같이 센다
        String hit = shieldHit(p.id(), commandText(command));
        if (hit != null) { // 보호 규칙에 걸린 명령(/msg 등)도 전달하지 않는다 — 서명 증거가 없어 서버에는 제출하지 않는다
            shieldDrop(p, hit, null);
            return false;
        }
        return allowDelivery(p);
    }

    public boolean allowChat(GamePlayer p, String text, Object message) {
        String hit = shieldHit(p.id(), text);
        if (hit != null) {
            shieldDrop(p, hit, message);
            return false;
        }
        return allowDelivery(p);
    }

    /** 채팅을 다른 사람에게 전달해도 되는가. 안 되면 보낸 사람에게만 안내한다. */
    public boolean allowDelivery(GamePlayer p) {
        UUID id = p.id();
        if (AdmitList.isPending(id)) { // 방장이 허용하기 전에는 채팅할 수 없다
            server.overlay(p, "msg.chat_pending", "§eYou can chat once the host admits you.");
            return false;
        }
        if (!applies(id) || !room.publicRoom() || allow(id, System.currentTimeMillis())) return true;
        server.overlay(p, "msg.chat_slow", "§eYou can send one chat message per second here.");
        return false;
    }

    public String shieldHit(UUID id, String text) {
        return applies(id) && !AdmitList.isPending(id) ? ChatShield.check(text) : null;
    }

    private void shieldDrop(GamePlayer p, String hit, Object message) {
        boolean child = ChatShield.CHILD.equals(hit);
        server.overlay(p, child ? "msg.shield_child" : "msg.shield_illegal",
                child ? "§cThis message was not delivered (child-safety rule)." : "§cThis message was not delivered (illegal/scam rule).");
        room.tellHost(child ? "msg.shield_host_child" : "msg.shield_host_illegal",
                child ? "§7[Safety] Did not deliver a message from %s (child safety)" : "§7[Safety] Did not deliver a message from %s (illegal/scam)",
                p.name());
        room.reportShield(p, message);
    }

    private boolean applies(UUID id) {
        return room.roomActive() && !id.equals(room.hostUuid());
    }

    static boolean flood(UUID id, long now) {
        ArrayDeque<Long> q = attempts.computeIfAbsent(id, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= FLOOD_WINDOW_MS) q.pollFirst();
            q.addLast(now);
            return q.size() >= FLOOD_LIMIT;
        }
    }

    static boolean allow(UUID id, long now) {
        Long last = lastDelivered.get(id);
        if (last != null && now - last < MIN_GAP_MS) return false;
        lastDelivered.put(id, now);
        return true;
    }

    /** 채팅 도배 기록은 나가면 지운다. */
    public static void forget(UUID id) {
        attempts.remove(id);
        lastDelivered.remove(id);
    }

    private static String head(String c) {
        int sp = c.indexOf(' ');
        String head = (sp < 0 ? c : c.substring(0, sp)).toLowerCase(Locale.ROOT);
        return head.startsWith("minecraft:") ? head.substring("minecraft:".length()) : head;
    }

    static boolean isChatLike(String command) {
        return CHAT_LIKE.contains(head(command.startsWith("/") ? command.substring(1) : command));
    }

    /** 명령에서 남에게 보이는 글 부분. */
    static String commandText(String command) {
        String c = command.startsWith("/") ? command.substring(1) : command;
        String head = head(c);
        if (head.equals("msg") || head.equals("tell") || head.equals("w")) {
            String[] parts = c.split(" ", 3);
            return parts.length > 2 ? parts[2] : "";
        }
        return c.contains(" ") ? c.substring(c.indexOf(' ') + 1) : "";
    }
}
