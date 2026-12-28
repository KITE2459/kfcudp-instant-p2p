package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.assertEquals;

import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.Test;

class RolesNameKeyTest {
    /** 서버 TestStreamerNameHashMatchesMod 와 같은 고정값. */
    @Test
    void 서버와_같은_해시() {
        TestEnv.install();
        for (String name : new String[]{"Kite 방송", " ｋｉｔｅ 방송 ", "KITE, 방송"}) {
            assertEquals("5c6a1ea6b44d7ccd82c0c434076bc5f46087c26b131a402544b5525c8a9b05cb", Roles.nameKey(name), name);
        }
    }
}
