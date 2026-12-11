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

    private static boolean joinable(String version) {
        return new RoomEntry("C", "t", "h", "", false, 1, 8, version, "u", "", 0, 0, false, false).joinable();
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
}
