package kfc.udp.core.quic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FailCodeTest {
    /** 사용자가 적어 보내는 코드라 모양이 바뀌면 제보를 못 읽는다. */
    @Test
    void shape() {
        assertEquals("P-A-h1s2r1-t1", QuicClient.failCode('P', false, "host 1 / srflx 2 / relay 1", true));
        assertEquals("T-R-h0s0r1-t0", QuicClient.failCode('T', true, "host 0 / srflx 0 / relay 1", false));
    }
}
