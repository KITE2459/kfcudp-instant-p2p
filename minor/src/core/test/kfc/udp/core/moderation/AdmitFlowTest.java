package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 원본 AdmitGate 의 동작(주석·e2e 로 확인된 것)을 게임 없이 못 박는다 — 마인크래프트 타입이 없어서 몇 초에 돈다. */
class AdmitFlowTest {

    private FakeGame g;
    private AdmitFlow flow;

    @BeforeEach
    void 준비() {
        AdmitList.pending.clear();
        synchronized (AdmitList.class) { AdmitList.trusted.clear(); }
        AdmitList.save();
        OpList.load();
        for (String n : List.copyOf(OpList.ops.keySet())) OpList.remove(n);
        g = new FakeGame();
        flow = new AdmitFlow(g, g);
    }

    @Test
    void 낯선_사람은_관전으로_대기한다() {
        FakeGame.P a = g.add("Alice", 10, 64, 10);
        flow.onJoin(a);
        assertTrue(AdmitList.isPending(a.id));
        assertTrue(a.spectator);
        assertTrue(a.hidden);
        assertEquals(List.of("Alice:msg.admit_wait"), g.overlays);
    }

    @Test
    void 접속_직후_한_번_더_관전으로_못_박는다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        flow.onJoin(a);
        a.spectator = false; // 바닐라가 그 사이 모드를 되돌렸다
        g.runDeferred();
        assertTrue(a.spectator);
    }

    @Test
    void 그_사이_허용되면_다시_못_박지_않는다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        flow.onJoin(a);
        flow.admit("Alice");
        a.spectator = false;
        g.runDeferred();
        assertFalse(a.spectator);
    }

    @Test
    void 방이_닫혀_있거나_확인이_꺼져_있으면_대기시키지_않는다() {
        g.roomActive = false;
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        flow.onJoin(a);
        assertFalse(AdmitList.isPending(a.id));
        g.roomActive = true;
        g.gate = false;
        FakeGame.P b = g.add("Bob", 0, 0, 0);
        flow.onJoin(b);
        assertFalse(AdmitList.isPending(b.id));
    }

    @Test
    void 방장_OP_허용한_사람은_바로_입장한다() {
        FakeGame.P host = g.add("Host", 0, 0, 0);
        g.host = host.id;
        flow.onJoin(host);
        assertFalse(AdmitList.isPending(host.id));

        FakeGame.P op = g.add("Oper", 0, 0, 0);
        g.ops.add(op.id);
        flow.onJoin(op);
        assertFalse(AdmitList.isPending(op.id));

        FakeGame.P file = g.add("FileOp", 0, 0, 0);
        OpList.add(file.id.toString(), "FileOp"); // 모드 ops.json
        flow.onJoin(file);
        assertFalse(AdmitList.isPending(file.id));

        FakeGame.P old = g.add("Old", 0, 0, 0);
        synchronized (AdmitList.class) { AdmitList.trusted.put(old.id.toString(), "Old"); }
        flow.onJoin(old);
        assertFalse(AdmitList.isPending(old.id));
    }

    @Test
    void 이상한_이름은_내보낸다() {
        FakeGame.P a = g.add("a b;c", 0, 0, 0);
        flow.onJoin(a);
        assertEquals(List.of("a b;c:msg.admit_denied"), g.kicks);
        assertFalse(AdmitList.isPending(a.id));
    }

    @Test
    void 허용하면_목록에_올라_방의_모드와_자리로_보낸다() {
        FakeGame.P a = g.add("Alice", 10.5, 64, -3.25);
        a.yaw = 90; a.pitch = 10;
        flow.onJoin(a);
        g.mode = "CREATIVE";
        assertEquals(1, flow.admit("alice"));
        assertFalse(AdmitList.isPending(a.id));
        assertTrue(AdmitList.isTrusted(a.id));
        assertFalse(a.hidden);
        assertEquals(List.of(a.id), g.tabAdds);
        assertEquals("gamemode creative Alice", g.commands.get(0));
        assertEquals("execute as Alice at @s run tp @s 10.50 64.00 -3.25 90.00 10.00", g.commands.get(1));
        assertEquals(List.of("Alice:msg.admitted"), g.overlays.subList(1, 2));
        assertEquals(0, flow.admit("Alice"), "이미 허용된 사람은 대기자가 아니다");
    }

    @Test
    void 거절하면_내보낸다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        flow.onJoin(a);
        assertEquals(1, flow.deny("Alice"));
        assertEquals(List.of("Alice:msg.admit_denied"), g.kicks);
        assertEquals(0, flow.deny("Alice"));
        assertFalse(AdmitList.isTrusted(a.id));
    }

    @Test
    void 대기_중_나가면_모드와_투명을_되돌린다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        flow.onJoin(a);
        flow.onLeave(a.id);
        assertFalse(a.hidden);
        assertEquals("gamemode survival Alice", g.commands.get(0));
        assertFalse(AdmitList.isPending(a.id));
    }

    @Test
    void 방을_닫으면_모든_대기자를_되돌린다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0), b = g.add("Bob", 0, 0, 0);
        flow.onJoin(a);
        flow.onJoin(b);
        flow.reset();
        assertTrue(AdmitList.pending.isEmpty());
        assertEquals(2, g.commands.stream().filter(c -> c.startsWith("gamemode survival")).count());
        assertFalse(a.hidden || b.hidden);
    }

    @Test
    void 틱에서_대기자를_제자리에_고정한다() {
        FakeGame.P a = g.add("Alice", 10, 64, 10);
        flow.onJoin(a);
        a.x = 15; a.spectator = false; a.hidden = false; a.cameraSelf = false; // 자유비행·모드 이탈·카메라 이동
        flow.tick();
        assertTrue(a.spectator);
        assertTrue(a.hidden);
        assertTrue(a.cameraSelf);
        assertEquals(List.of("10.0,64.0,10.0"), a.teleports);
        assertEquals(10, a.x);
    }

    @Test
    void 틱에서_제자리면_순간이동하지_않는다() {
        FakeGame.P a = g.add("Alice", 10, 64, 10);
        flow.onJoin(a);
        flow.tick();
        assertTrue(a.teleports.isEmpty());
    }

    @Test
    void 두_틱_뒤_탭_목록을_정리한다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0), b = g.add("Bob", 0, 0, 0);
        flow.onJoin(a);
        flow.tick();
        assertTrue(g.tabRemovals.isEmpty(), "첫 틱에는 아직 기다린다");
        flow.tick();
        assertEquals(List.of("Bob<-1"), g.tabRemovals, "대기자 Alice 를 다른 사람(Bob)의 목록에서 뺀다");
    }

    @Test
    void 대기_시간이_지나면_내보낸다() {
        AdmitList.pending.put(java.util.UUID.randomUUID(), new AdmitList.Pending("Old", 0, 0, 0, 0f, 0f,
                System.currentTimeMillis() - AdmitList.PENDING_TTL_MS - 1000));
        flow.tick();
        assertEquals(List.of("Old:msg.admit_denied"), g.kicks);
    }

    @Test
    void 참여_안내는_방장에게만_가고_허용하면_나머지에게_간다() {
        FakeGame.P host = g.add("Host", 0, 0, 0);
        g.host = host.id;
        FakeGame.P a = g.add("Alice", 0, 0, 0), c = g.add("Carol", 0, 0, 0);
        flow.onJoin(a);
        flow.announceHold(a.id, "Alice", "Alice 참여");
        assertEquals(List.of("Host:Alice"), g.holdNotices);
        assertTrue(c.chat.isEmpty());
        flow.admit("Alice");
        assertEquals(List.of("Alice 참여"), c.chat, "허용하면 방장을 뺀 모두에게");
        assertTrue(host.chat.isEmpty(), "방장은 이미 봤다");
    }
}
