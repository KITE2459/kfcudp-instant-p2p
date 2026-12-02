package kfc.udp.core.update;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseNotesCompatLineTest {

    @Test
    void 호환_문구는_버전의_앞_두_자리로_첫_줄에_붙고_1_8_전_항목은_그대로다() {
        var out = ReleaseNotes.withCompatLine(List.of(
                new ReleaseNotes.Entry("1.8.2", "", List.of("고침"), List.of("fix")),
                new ReleaseNotes.Entry("1.7.4", "", List.of("옛 문구"), List.of("old"))));
        assertEquals(List.of("**1.8.x간에 공방이 호환됩니다.**", "고침"), out.get(0).ko());
        assertEquals(List.of("**Public rooms are compatible across 1.8.x.**", "fix"), out.get(0).en());
        assertEquals(List.of("옛 문구"), out.get(1).ko());
    }
}
