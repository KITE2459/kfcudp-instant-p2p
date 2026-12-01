package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RanksTest {

    private final UUID dev = UUID.randomUUID(), sup = UUID.randomUUID(), str = UUID.randomUUID(), none = UUID.randomUUID();

    @BeforeEach
    void 준비() {
        TestEnv.install();
        HostRoom.activeInviteCode = null;
        GuestRoom.reset();
        Ranks.receive(Map.of(dev, 3, sup, 2, str, 1));
    }

    @AfterEach
    void 정리() {
        Ranks.clear();
        HostRoom.activeInviteCode = null;
    }

    @Test
    void 받은_목록으로_등급과_특혜를_정한다() {
        assertEquals("dev", Ranks.suffix(dev));
        assertEquals(1, Ranks.priority(str));
        assertEquals(0, Ranks.priority(none));
        assertTrue(Ranks.hasPerk(sup));
        assertFalse(Ranks.hasPerk(str));
        assertEquals("instant-p2p.msg.you_are_supporter", Ranks.messageKey(sup));
        assertNull(Ranks.messageKey(none));
    }

    @Test
    void 방장은_받은_목록을_쓰지_않는다() {
        HostRoom.activeInviteCode = "ABCD";
        assertEquals(0, Ranks.priority(dev), "서명 목록에 없는 사람");
    }

    @Test
    void 권한_조건이_안_되는_방송인은_0_방장은_최상위() {
        assertEquals(0, Ranks.effectivePriority(str, false, 4));
        assertEquals(3, Ranks.effectivePriority(dev, false, 4));
        assertEquals(4, Ranks.effectivePriority(none, true, 4));
    }

    @Test
    void 내려보내는_목록에는_등급자만() {
        assertEquals(Map.of(dev, 3), Ranks.rankMap(List.of(dev, sup, none), id -> !id.equals(sup)));
    }
}
