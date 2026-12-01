package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import kfc.udp.core.TestEnv;
import kfc.udp.core.chatguard.ChatGate;
import kfc.udp.core.game.GamePlayer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FakeGame 이 이 패키지에 있어 채팅 관문 시험도 여기 둔다. */
class ChatGateTest {

    private final FakeGame g = new FakeGame();
    private boolean publicRoom;
    private final List<String> hostLines = new ArrayList<>();
    private ChatGate gate;
    private FakeGame.P guest;

    @BeforeEach
    void 준비() {
        TestEnv.install();
        guest = g.add("Guest" + System.nanoTime(), 0, 0, 0);
        gate = new ChatGate(g, new ChatGate.Room() {
            @Override public boolean roomActive() { return g.roomActive; }
            @Override public boolean publicRoom() { return publicRoom; }
            @Override public UUID hostUuid() { return g.host; }
            @Override public void tellHost(String key, String fallback, String name) { hostLines.add(key + ":" + name); }
            @Override public void reportShield(GamePlayer p, Object message) {}
        });
    }

    @Test
    void 일초에_다섯_번이면_내보낸다() {
        for (int i = 0; i < 4; i++) assertFalse(gate.onPacket(guest));
        assertTrue(gate.onPacket(guest));
        assertEquals(List.of(guest.name + ":msg.chat_flood"), g.kicks);
    }

    @Test
    void 방이_아니면_세지_않는다() {
        g.roomActive = false;
        for (int i = 0; i < 20; i++) assertFalse(gate.onPacket(guest));
    }

    @Test
    void 공개_방만_일초에_한_번() {
        assertTrue(gate.allowDelivery(guest));
        assertTrue(gate.allowDelivery(guest));
        publicRoom = true;
        assertTrue(gate.allowDelivery(guest));
        assertFalse(gate.allowDelivery(guest));
        assertEquals(List.of(guest.name + ":msg.chat_slow"), g.overlays);
    }

    @Test
    void 채팅이_아닌_명령은_그대로_통과() {
        publicRoom = true;
        for (int i = 0; i < 20; i++) assertTrue(gate.allowCommand(guest, "/gamemode creative"));
        assertTrue(g.kicks.isEmpty());
    }

    @Test
    void 대기자는_채팅도_명령도_못_쓴다() {
        AdmitList.pending.put(guest.id, new AdmitList.Pending(guest.name, 0, 0, 0, 0, 0, 0));
        try {
            assertFalse(gate.allowDelivery(guest));
            assertFalse(gate.allowCommand(guest, "gamemode creative"));
        } finally {
            AdmitList.pending.remove(guest.id);
        }
    }
}
