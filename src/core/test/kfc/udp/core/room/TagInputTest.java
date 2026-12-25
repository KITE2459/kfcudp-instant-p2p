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
        assertNull(TagInput.add(tags, " #a, ,b "));
        assertEquals(List.of("a", "b"), tags);
        assertEquals("instant-p2p.wizard.tags.err.dup", TagInput.add(tags, "A").key());
        assertEquals("instant-p2p.wizard.tags.err.long", TagInput.add(tags, "x".repeat(25)).key());
        assertEquals("instant-p2p.wizard.tags.err.full", TagInput.add(tags, "c,d,e,f").key());
        assertEquals(5, tags.size());
    }
}
