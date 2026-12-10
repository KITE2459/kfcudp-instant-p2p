package kfc.udp.core.update;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class UpdateAlertsTest {

    private final UpdateAlerts a = new UpdateAlerts();

    @Test
    void 힌트는_분당_한_번() {
        assertTrue(a.takeHint(1_000));
        assertFalse(a.takeHint(60_999));
        assertTrue(a.takeHint(61_000));
    }

    @Test
    void 같은_버전은_한_번_관문에서는_간격을_두고_다시() {
        assertTrue(a.takeAnnounce("1.8", false, 0));
        assertFalse(a.takeAnnounce("1.8", false, 100_000));
        assertTrue(a.takeAnnounce("1.8", true, 100_000));
        assertFalse(a.takeAnnounce("1.8", true, 103_000));
        assertTrue(a.takeAnnounce("1.9", false, 103_000));
    }
}
