package kfc.udp.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PublicRoomIdsTest {

    @Test
    void 네_번째_자리는_호환_판단에서_뺀다() {
        assertEquals("1.7.4", PublicRoomIds.compatVersion("1.7.4.1"));
        assertEquals("1.7.4", PublicRoomIds.compatVersion("1.7.4"));
        assertEquals("1.7.5", PublicRoomIds.compatVersion("1.7.5"));
    }

    @Test
    void 패치_버전은_같은_로비_다른_마이너는_다른_로비() {
        assertEquals(PublicRoomIds.versionTag("1.7.4"), PublicRoomIds.versionTag("1.7.4.1"));
        assertEquals(PublicRoomIds.versionTag("1.7.4.1"), PublicRoomIds.versionTag("1.7.4.2"));
        assertNotEquals(PublicRoomIds.versionTag("1.7.4"), PublicRoomIds.versionTag("1.7.5"));
    }

    @Test
    void 옛_1_7_4_모드가_계산하는_값과_같다() {
        // 옛 모드는 SHA-256("1.7.4") 앞 8바이트를 그대로 썼다 — 이 값이 바뀌면 이미 배포된 모드와 공방이 갈라진다.
        assertEquals("b4767a7b3482b4c3", PublicRoomIds.versionTag("1.7.4"));
    }

    @Test
    void 로비_이름은_채널_대소문자를_가리지_않는다() {
        assertEquals(PublicRoomIds.lobbyId("Build", 1, "1.7.5"), PublicRoomIds.lobbyId("build", 1, "1.7.5"));
        assertNotEquals(PublicRoomIds.lobbyId("a", 1, "1.7.5"), PublicRoomIds.lobbyId("b", 1, "1.7.5"));
        assertNotEquals(PublicRoomIds.lobbyId("a", 0, "1.7.5"), PublicRoomIds.lobbyId("a", 1, "1.7.5"));
        assertTrue(PublicRoomIds.lobbyId("", 2, "1.7.5").endsWith("_2"));
    }

    @Test
    void 샤드는_범위_안이다() {
        for (String c : new String[]{"A", "ZZZZ", "84Q38RX5DS", "", "가나다"}) {
            int s = PublicRoomIds.shardFor(c);
            assertTrue(s >= 0 && s < PublicRoomIds.SHARD_COUNT, c);
        }
    }
}
