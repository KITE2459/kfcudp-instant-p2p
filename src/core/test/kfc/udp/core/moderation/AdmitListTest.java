package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdmitListTest {

    private static final UUID A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @BeforeEach
    void 초기화() {
        AdmitList.pending.clear();
        synchronized (AdmitList.class) { AdmitList.trusted.clear(); }
        AdmitList.save();
    }

    @Test
    void 허용한_사람은_파일에_남는다() {
        synchronized (AdmitList.class) { AdmitList.trusted.put(A.toString(), "Alice"); }
        AdmitList.save();
        synchronized (AdmitList.class) { AdmitList.trusted.clear(); }
        AdmitList.load();
        assertTrue(AdmitList.isTrusted(A));
        assertEquals(java.util.List.of("Alice"), AdmitList.trustedNames());
    }

    @Test
    void 허용_목록에서_뺀다() {
        synchronized (AdmitList.class) { AdmitList.trusted.put(A.toString(), "Alice"); }
        AdmitList.save();
        assertEquals(1, AdmitList.untrust("alice"));
        assertEquals(0, AdmitList.untrust("alice"));
        assertFalse(AdmitList.isTrusted(A));
    }

    @Test
    void 대기자_찾기() {
        AdmitList.pending.put(A, new AdmitList.Pending("Alice", 1, 2, 3, 0f, 0f, 0L));
        assertTrue(AdmitList.isPending(A));
        assertEquals(A, AdmitList.findPending("ALICE"));
        assertNull(AdmitList.findPending("Bob"));
        assertEquals(java.util.List.of("Alice"), AdmitList.pendingNames());
    }

    @Test
    void 자리_이탈_판정() {
        AdmitList.Pending p = new AdmitList.Pending("A", 10, 64, 10, 90f, 0f, 0L);
        assertFalse(AdmitList.drifted(10, 64, 10, 90f, 0f, p));
        assertFalse(AdmitList.drifted(10.01, 64, 10, 90.2f, 0.2f, p), "아주 작은 흔들림은 무시");
        assertTrue(AdmitList.drifted(11, 64, 10, 90f, 0f, p), "위치가 움직였다");
        assertTrue(AdmitList.drifted(10, 64, 10, 120f, 0f, p), "시점이 돌았다");
        assertEquals(10f, AdmitList.angleDiff(0f, 350f), 0.001f, "각도 차는 360 도를 돌아서 잰다");
    }

    @Test
    void 닉네임_형식() {
        assertTrue(AdmitList.NAME.matcher("Alice_01").matches());
        assertFalse(AdmitList.NAME.matcher("a b").matches());
        assertFalse(AdmitList.NAME.matcher("12345678901234567").matches());
    }
}
