package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TagInputTest {

    @BeforeEach
    void 준비() {
        TestEnv.install();
    }

    @Test
    void 샵과_빈칸을_떼고_중복과_길이와_개수를_알린다() {
        List<String> tags = new ArrayList<>();
        assertEquals("instant-p2p.wizard.tags.err.long", TagInput.add(tags, "x".repeat(25)).key());
        assertNull(TagInput.add(tags, " #a, , "));
        assertEquals(List.of("a"), tags);
        assertEquals("instant-p2p.wizard.tags.err.full", TagInput.add(tags, "b").key());
        assertTrue(TagInput.has(tags, " A "));
        assertEquals(1, tags.size());
    }
}
