package kfc.udp.core.room;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientTickRateTest {
    @Test void followsOnlyFasterServerWithinLimit() {
        assertEquals(25f, ClientTickRate.targetMillis(50, 25, true));
        assertEquals(10f, ClientTickRate.targetMillis(50, 5, true)); // 상한 100
        assertEquals(50f, ClientTickRate.targetMillis(50, 25, false));
        assertEquals(100f, ClientTickRate.targetMillis(100, 100, true)); // 느린 서버는 바닐라 그대로
    }

    @Test void reportsMeasuredTicks() {
        assertEquals(45, ClientTickRate.measured(45, 1000));
        assertEquals(60, ClientTickRate.measured(61, 1013));
        assertEquals(100, ClientTickRate.measured(103, 1000)); // 상한
        assertEquals(12, ClientTickRate.measured(12, 1000));  // 20 아래도 그대로
    }
}
