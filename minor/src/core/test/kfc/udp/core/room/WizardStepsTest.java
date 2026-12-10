package kfc.udp.core.room;

import static kfc.udp.core.room.WizardSteps.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WizardStepsTest {

    @Test
    void 비공개_방은_태그를_건너뛴다() {
        assertEquals(Step.STREAMERS, move(Step.ROOM, 1, false));
        assertEquals(Step.TAGS, move(Step.ROOM, 1, true));
        assertEquals(Step.ROOM, move(Step.STREAMERS, -1, false));
        assertEquals(4, count(false));
        assertEquals(5, count(true));
        assertEquals(2, index(Step.STREAMERS, false));
        assertEquals(3, index(Step.STREAMERS, true));
    }

    @Test
    void 끝에서는_그대로() {
        assertEquals(Step.ROOM, move(Step.ROOM, -1, true));
        assertEquals(Step.CONFIRM, move(Step.CONFIRM, 1, true));
    }
}
