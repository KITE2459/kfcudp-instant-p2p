package kfc.udp.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 내 방에 다는 태그·스트리머(방장용, room.json)와 방 목록 필터(접속자용, settings.json)는 서로 안 건드린다 — 방을 한 번 열었더니 필터가 바뀌던 버그. */
class WatchFilterTest {
    @BeforeEach
    void reset() {
        TestEnv.install();
        clear();
    }

    @AfterEach
    void clear() {
        P2PConfig.setChannels("");
        P2PConfig.setChannelAnd(false);
        P2PConfig.setStreamerChannel("");
        P2PConfig.setWatch("", false, "");
    }

    @Test
    void 방에_태그를_달아도_필터는_그대로다() {
        P2PConfig.setChannels("minigame");
        P2PConfig.setChannelAnd(true);
        P2PConfig.setStreamerChannel("someStreamer");

        assertTrue(P2PConfig.seesAllRooms(), "필터가 비어 있으니 모든 방이 보여야 한다");
        assertEquals(List.of(), P2PConfig.getWatchChannels());
        assertEquals(List.of(), P2PConfig.getWatchStreamerChannels());
        assertFalse(P2PConfig.isWatchAnd());
        assertEquals("", P2PConfig.getWatchKey().replace("|", ""));
    }

    @Test
    void 필터를_바꿔도_내_방_태그는_그대로다() {
        P2PConfig.setChannels("minigame");
        P2PConfig.setStreamerChannel("someStreamer");
        P2PConfig.setWatch("a,b", true, "x");

        assertEquals("minigame", P2PConfig.getChannel());
        assertEquals("someStreamer", P2PConfig.getStreamerChannel());
        assertFalse(P2PConfig.isChannelAnd());
        assertEquals("a,b", P2PConfig.getWatchChannel());
        assertTrue(P2PConfig.isWatchAnd());
        assertEquals("x", P2PConfig.getWatchStreamerChannel());
        assertFalse(P2PConfig.seesAllRooms());
    }

    @Test
    void 저장_위치가_다르다() throws Exception {
        P2PConfig.setChannels("hostTag");
        P2PConfig.setWatch("watchTag", false, "");
        Path dir = Path.of("config", "instant-p2p");
        String room = Files.readString(dir.resolve("room.json"));
        String settings = Files.readString(dir.resolve("settings.json"));
        assertTrue(room.contains("hostTag") && !room.contains("watchTag"), room);
        assertTrue(settings.contains("watchTag") && !settings.contains("hostTag"), settings);
    }
}
