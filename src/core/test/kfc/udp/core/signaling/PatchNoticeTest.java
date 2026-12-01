package kfc.udp.core.signaling;

import static org.junit.jupiter.api.Assertions.*;

import kfc.udp.core.TestEnv;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.PublicRoomIds;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PatchNoticeTest {

    @BeforeEach
    void 준비() {
        TestEnv.install();
    }

    @Test
    void 켠_뒤에_알게_된_패치는_무시하고_마이너_이상은_받는다() {
        P2PConfig.initVersions("26.3", "1.7.5");
        String line = PublicRoomIds.compatVersion(P2PConfig.MOD_VERSION);
        assertTrue(ModVersionCheck.isPatchOnly(line + ".9"));
        assertFalse(ModVersionCheck.ignore(false, line + ".9"), "켤 때의 첫 답은 반영한다");
        assertTrue(ModVersionCheck.ignore(true, line + ".9"));
        assertFalse(ModVersionCheck.ignore(true, "99.0.0"));
    }
}
