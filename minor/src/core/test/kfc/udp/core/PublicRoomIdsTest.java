package kfc.udp.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PublicRoomIdsTest {

    @Test
    void 셋째_자리부터는_호환_판단에서_뺀다() {
        assertEquals("1.8", PublicRoomIds.compatVersion("1.8"));
        assertEquals("1.8", PublicRoomIds.compatVersion("1.8.1"));
        assertEquals("1.8", PublicRoomIds.compatVersion("1.8.0.2"));
        assertEquals("2.0", PublicRoomIds.compatVersion("2.0.3"));
    }

    @Test
    void 마이너는_같은_로비_메인이_다르면_다른_로비() {
        assertEquals(PublicRoomIds.versionTag("1.8"), PublicRoomIds.versionTag("1.8.1"));
        assertEquals(PublicRoomIds.versionTag("1.8.1"), PublicRoomIds.versionTag("1.8.2"));
        assertNotEquals(PublicRoomIds.versionTag("1.8"), PublicRoomIds.versionTag("1.9"));
        assertNotEquals(PublicRoomIds.versionTag("1.8"), PublicRoomIds.versionTag("2.8"));
    }

    @Test
    void 배포한_1_8_이_계산하는_값은_바뀌지_않는다() {
        // SHA-256("1.8") 앞 8바이트 — 이 값이 바뀌면 이미 배포된 1.8.x 와 공방이 갈라진다.
        assertEquals("a97b042d7bd59d92", PublicRoomIds.versionTag("1.8.3"));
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
