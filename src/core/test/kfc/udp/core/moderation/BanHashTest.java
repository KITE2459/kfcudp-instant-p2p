package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BanHashTest {
    // 시그널링 서버(hostbans_test.go)와 같은 값 — 둘 중 하나만 바꾸면 운영 화면이 방장 밴을 못 푼다.
    @Test
    void 서버와_같은_해시다() {
        assertEquals("h9zZGLIQQP4", BanHash.of("8RU8SXYPR4", "a15a7e4f-3685-4378-a96c-e32092c881ce"));
    }

    @Test
    void 하이픈_없는_UUID_는_다른_값이다() {
        assertNotEquals(BanHash.of("8RU8SXYPR4", "a15a7e4f-3685-4378-a96c-e32092c881ce"), BanHash.of("8RU8SXYPR4", "a15a7e4f36854378a96ce32092c881ce"));
    }

    @Test
    void 여러_개는_쉼표로_잇는다() {
        assertEquals(BanHash.of("R", "a") + "," + BanHash.of("R", "b"), BanHash.encode("R", List.of("a", "b")));
        assertEquals("", BanHash.encode("R", List.of()));
    }
}
