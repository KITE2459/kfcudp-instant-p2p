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
        P2PConfig.setStreamerChannel("");
        P2PConfig.setWatch("");
    }

    @Test
    void 방에_채널을_달아도_필터는_그대로다() {
        P2PConfig.setChannels("minigame,second");
        P2PConfig.setStreamerChannel("someStreamer");

        assertEquals("minigame", P2PConfig.getChannel(), "방의 채널은 첫 번째 하나만");
        assertEquals(List.of(), P2PConfig.getWatchChannels());
        assertEquals("", P2PConfig.getWatchKey());
    }

    @Test
    void 필터를_바꿔도_내_방_채널은_그대로다() {
        P2PConfig.setChannels("minigame");
        P2PConfig.setWatch("a b, AB ,c");

        assertEquals("minigame", P2PConfig.getChannel());
        assertEquals("a b,c", P2PConfig.getWatchChannel(), "띄어쓰기·대소문자만 다르면 같은 채널");
    }

    @Test
    void 저장_위치가_다르다() throws Exception {
        P2PConfig.setChannels("hostTag");
        P2PConfig.setWatch("watchTag");
        Path dir = Path.of("config", "instant-p2p");
        String room = Files.readString(dir.resolve("room.json"));
        String settings = Files.readString(dir.resolve("settings.json"));
        assertTrue(room.contains("hostTag") && !room.contains("watchTag"), room);
        assertTrue(settings.contains("watchTag") && !settings.contains("hostTag"), settings);
    }
}
