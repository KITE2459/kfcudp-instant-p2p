package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OpListTest {

    private static final String U = "33333333-3333-3333-3333-333333333333";

    @BeforeEach
    void 초기화() {
        OpList.load();
        for (String n : java.util.List.copyOf(OpList.ops.keySet())) OpList.remove(n);
        OpList.grantedHere.clear();
    }

    @Test
    void 추가_확인_제거() {
        assertFalse(OpList.contains(U));
        OpList.add(U, "Carol");
        assertTrue(OpList.contains(U.toUpperCase()), "UUID 는 대소문자를 가리지 않는다");
        assertEquals(java.util.List.of("Carol"), OpList.names());
        assertTrue(OpList.remove(U));
        assertFalse(OpList.remove(U));
    }

    @Test
    void 파일에_바닐라_형식으로_저장되고_다시_읽힌다() {
        OpList.add(U, "Carol");
        OpList.load();
        assertTrue(OpList.contains(U));
        var o = OpList.ops.get(OpList.key(U));
        assertEquals(2, o.get("level").getAsInt());
        assertFalse(o.get("bypassesPlayerLimit").getAsBoolean());
    }

    @Test
    void 이미_있으면_그대로() {
        OpList.add(U, "Carol");
        OpList.add(U, "Other");
        assertEquals(java.util.List.of("Carol"), OpList.names());
    }

    @Test
    void 이번_방에서_올린_사람_기록() {
        OpList.noteGranted(U);
        assertTrue(OpList.grantedHere.contains(OpList.key(U)));
        OpList.add(U, "Carol");
        OpList.remove(U);
        assertFalse(OpList.grantedHere.contains(OpList.key(U)), "제거하면 기록도 뺀다");
    }
}
