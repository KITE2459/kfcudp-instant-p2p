package kfc.udp.core.moderation;

import static kfc.udp.core.moderation.ExpelFlow.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExpelFlowTest {

    private static final class Room implements ExpelFlow.Room {
        boolean active = true, entitled = true;
        final Map<UUID, Integer> priority = new HashMap<>();
        int broadcasts;

        @Override public boolean roomActive() { return active; }
        @Override public int priority(UUID id) { return priority.getOrDefault(id, 0); }
        @Override public boolean streamerEntitled(UUID id) { return entitled; }
        @Override public void broadcastRoomState() { broadcasts++; }
    }

    private FakeGame g;
    private final Room room = new Room();
    private ExpelFlow flow;
    private FakeGame.P host, dev, streamer, other;

    @BeforeEach
    void 준비() {
        ExpelList.holders.clear();
        g = new FakeGame();
        host = g.add("Host", 0, 0, 0);
        g.host = host.id;
        dev = g.add("Dev", 0, 0, 0);
        streamer = g.add("Streamer", 0, 0, 0);
        other = g.add("Other", 0, 0, 0);
        room.priority.put(dev.id, 3);
        room.priority.put(streamer.id, 1);
        flow = new ExpelFlow(g, room);
    }

    @Test
    void 등급이_높아야_추방한다() {
        flow.handleRequest(other, ACTION_EXPEL, streamer.id);
        assertTrue(g.namedKicks.isEmpty(), "등급 없는 사람은 못 한다");
        flow.handleRequest(streamer, ACTION_EXPEL, dev.id);
        assertTrue(g.namedKicks.isEmpty(), "낮은 등급은 높은 등급을 못 한다");
        flow.handleRequest(dev, ACTION_EXPEL, other.id);
        assertEquals(List.of("Other:instant-p2p.msg.expelled_by:Dev"), g.namedKicks);
        assertTrue(ExpelList.isExpelled(other.id));
    }

    @Test
    void 방장은_대상이_아니다() {
        flow.handleRequest(dev, ACTION_EXPEL, host.id);
        flow.dispatch(dev.id, ACTION_KICK, host.id);
        assertTrue(g.namedKicks.isEmpty());
        assertFalse(ExpelList.isExpelled(host.id));
    }

    @Test
    void 방송인은_권한이_있는_방에서만_추방_해제는_항상() {
        room.entitled = false;
        flow.handleRequest(streamer, ACTION_EXPEL, other.id);
        flow.handleRequest(streamer, ACTION_KICK, other.id);
        assertTrue(g.namedKicks.isEmpty());
        ExpelList.holders.computeIfAbsent(other.id, k -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(streamer.id);
        flow.handleRequest(streamer, ACTION_READMIT, other.id);
        assertFalse(ExpelList.isExpelled(other.id));
    }

    @Test
    void 여러_명이_건_추방은_모두_풀어야_풀린다() {
        flow.handleRequest(dev, ACTION_EXPEL, other.id);
        flow.dispatch(host.id, ACTION_EXPEL, other.id);
        assertEquals(1, g.namedKicks.size(), "이미 추방이면 다시 내보내지 않는다");
        flow.onLeave(dev.id);
        assertTrue(ExpelList.isExpelled(other.id));
        flow.onLeave(host.id);
        assertFalse(ExpelList.isExpelled(other.id));
    }

    @Test
    void 강퇴는_기록을_남기지_않는다() {
        flow.handleRequest(dev, ACTION_KICK, other.id);
        assertEquals(List.of("Other:instant-p2p.msg.kicked_by:Dev"), g.namedKicks);
        assertFalse(ExpelList.isExpelled(other.id));
    }

    @Test
    void 접속_중이_아닌_사람도_추방_목록에는_올린다() {
        UUID away = UUID.randomUUID();
        flow.handleRequest(dev, ACTION_EXPEL, away);
        assertTrue(ExpelList.isExpelled(away));
        assertTrue(g.namedKicks.isEmpty());
    }

    @Test
    void 방_상태_요청은_등급과_무관하고_2초에_한_번() {
        flow.handleRequest(other, ACTION_REQUEST_STATE, other.id);
        flow.handleRequest(other, ACTION_REQUEST_STATE, other.id);
        assertEquals(1, room.broadcasts);
        room.active = false;
        new ExpelFlow(g, room).handleRequest(other, ACTION_REQUEST_STATE, other.id);
        assertEquals(1, room.broadcasts, "이 모드의 방이 아니면 답하지 않는다");
    }
}
