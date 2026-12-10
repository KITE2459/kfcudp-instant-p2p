package kfc.udp.core.signaling;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ModVersionCheckTest {

    @Test
    void 숫자_자리별로_비교한다() {
        assertTrue(ModVersionCheck.compare("1.7.10", "1.7.9") > 0);
        assertTrue(ModVersionCheck.compare("1.7.4", "1.7.5") < 0);
        assertEquals(0, ModVersionCheck.compare("1.7.4", "1.7.4"));
    }

    @Test
    void 네_자리까지_받는다() {
        assertTrue(ModVersionCheck.compare("1.7.4.1", "1.7.4") > 0);
        assertTrue(ModVersionCheck.compare("1.7.4.1", "1.7.5") < 0);
        assertTrue(ModVersionCheck.compare("1.7.4.2", "1.7.4.1") > 0);
    }
}
