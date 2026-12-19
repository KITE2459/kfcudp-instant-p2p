package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import kfc.udp.core.TestEnv;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.room.PublicRoomBrowser.RoomEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JoinableRoomTest {
    @BeforeEach
    void env() {
        TestEnv.install();
        P2PConfig.MC_VERSION = "26.3";
    }

    @AfterEach
    void reset() {
        PublicRoomBrowser.joinsOlder = false;
        P2PConfig.MC_VERSION = BEFORE;
    }

    private static final String BEFORE = P2PConfig.MC_VERSION;

    private static RoomEntry room(String version) {
        return new RoomEntry("C", "t", "h", "", false, 1, 8, version, "u", "", 0, 0, false, false);
    }

    private static boolean joinable(String version) {
        return room(version).joinable();
    }

    @Test
    void 낮은_버전은_변환기가_있을_때만_들어간다() {
        assertTrue(joinable(P2PConfig.MC_VERSION));
        assertFalse(joinable("1.0"));
        PublicRoomBrowser.joinsOlder = true;
        assertTrue(joinable("1.0"));
        assertFalse(joinable("999.0"));
        assertFalse(joinable(""));
    }

    @Test
    void 방장이_ViaVersion이면_변환기_없이도_들어간다() {
        assertTrue(joinable("1.0+"));
        assertTrue(joinable(P2PConfig.MC_VERSION + "+"));
        assertFalse(joinable("999.0+"));
    }

    @Test
    void ViaVersion으로_들어가는_낮은_버전_방만_viaHosted다() {
        assertTrue(room("1.0+").viaHosted());
        assertFalse(room(P2PConfig.MC_VERSION + "+").viaHosted()); // 같은 버전이면 따로 알릴 것이 없다
        assertFalse(room("1.0").viaHosted());                      // ViaVersion 표시가 없으면(변환기로 들어가는 방) 버전을 그대로 보인다
        assertFalse(room("999.0+").viaHosted());                   // 더 새 버전 방은 못 들어간다
    }
}
