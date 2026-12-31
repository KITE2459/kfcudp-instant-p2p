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
        PublicRoomBrowser.translates = false;
        P2PConfig.MC_VERSION = BEFORE;
    }

    private static final String BEFORE = P2PConfig.MC_VERSION;

    private static RoomEntry room(String version) {
        return new RoomEntry("C", "t", "h", "", 1, 8, version, "u", "", 0, 0, false, false);
    }

    private static boolean joinable(String version) {
        return room(version).joinable();
    }

    @Test
    void 낮은_버전은_변환기가_있을_때만_들어간다() {
        assertTrue(joinable(P2PConfig.MC_VERSION));
        assertFalse(joinable("1.0"));
        PublicRoomBrowser.translates = true;
        assertTrue(joinable("1.0"));
        assertTrue(joinable("999.0")); // ViaFabricPlus 는 양방향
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

    @Test
    void 그대로_들어가는_방은_변환기_대상이_내_버전이다() {
        PublicRoomBrowser.translates = true;
        assertEquals(P2PConfig.MC_VERSION, room("1.0+").targetVersion());   // 방장 Via: 낮춰 알린 버전을 따르지 않는다
        assertEquals(P2PConfig.MC_VERSION, room("999.0-").targetVersion()); // 방장 ViaBackwards
        assertEquals("1.0", room("1.0").targetVersion());                   // 내 변환기로만 들어가는 방은 방 버전
    }

    @Test
    void 프로토콜이_같으면_바닐라처럼_들어가고_방향별_Via를_따른다() {
        P2PConfig.MC_PROTOCOL = 772;
        try {
            assertTrue(joinable("1.21.8/772"));          // 이름이 달라도 프로토콜이 같다
            assertFalse(joinable("1.21.6/771"));
            assertTrue(joinable("1.21.6/771+"));          // 낮은 방 + 방장 ViaVersion
            assertFalse(joinable("1.21.6/771-"));
            assertFalse(joinable("1.21.11/774+"));        // 높은 방은 ViaVersion 만으로는 못 간다
            assertTrue(joinable("1.21.11/774+-"));        // ViaBackwards
            assertEquals("1.21.11", room("1.21.11/774+-").baseVersion());
            assertEquals("26.4.1-rc.1", room(PublicRoomBrowser.versionSpec("26.4.1-rc.1", 800, false, false)).baseVersion());
        } finally {
            P2PConfig.MC_PROTOCOL = 0;
        }
    }
}
