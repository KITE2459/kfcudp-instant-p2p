package kfc.udp.core.room;

import static kfc.udp.core.room.RoomListState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import kfc.udp.core.TestEnv;
import kfc.udp.core.room.PublicRoomBrowser.RoomEntry;
import kfc.udp.core.room.PublicRoomBrowser.Snapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RoomListStateTest {

    private final RoomListState state = new RoomListState();

    @BeforeEach
    void 준비() {
        TestEnv.install();
    }

    private static Snapshot snap(int baseline, int limit, String... codes) {
        List<RoomEntry> rooms = new ArrayList<>();
        for (String c : codes) rooms.add(new RoomEntry(c, "t" + c, "h", "", false, 1, 8, "1.7.5", "u", "", 0, c.charAt(0), false, false));
        return new Snapshot(rooms, baseline, limit, false, "", null);
    }

    private static List<String> codes(List<RoomEntry> l) {
        return l.stream().map(RoomEntry::code).toList();
    }

    @Test
    void 옛_질문의_답은_무시한다() {
        state.update(snap(1, 30, "A"), 1, 0, null);
        assertEquals(List.of("A"), codes(state.update(snap(1, 30, "B"), 2, 10, null)));
    }

    @Test
    void 삭제됨은_시간이_지나도_저절로_치워지지_않는다() {
        state.update(snap(1, 30, "A", "B"), 1, 0, null);
        state.update(snap(1, 30, "A"), 1, 100, null);
        List<RoomEntry> later = state.update(snap(1, 30, "A"), 1, 600_000, null);
        assertEquals(List.of("A", "B"), codes(later));
        assertTrue(state.isRemoved("B", 600_000));
    }

    @Test
    void 같은_방장이_같은_제목으로_다시_열면_옛_삭제됨은_치운다() {
        state.update(snap(1, 30, "A"), 1, 0, null);
        state.update(new Snapshot(List.of(), 1, 30, false, "", null), 1, 100, null);
        assertEquals(List.of("A"), codes(state.update(new Snapshot(List.of(), 1, 30, false, "", null), 1, 200, null))); // 삭제됨으로 남음
        RoomEntry reopened = new RoomEntry("Z", "tA", "h", "", false, 1, 8, "1.7.5", "u", "", 0, 1, false, false);
        assertEquals(List.of("Z"), codes(state.update(new Snapshot(List.of(reopened), 1, 30, false, "", null), 1, 300, null)));
        assertFalse(state.isRemoved("A", 600_000));
    }

    @Test
    void 사라진_방은_유예_뒤에_삭제됨이고_치우기_전까지_남는다() {
        state.update(snap(1, 30, "A", "B"), 1, 0, null);
        List<RoomEntry> after = state.update(snap(1, 30, "A"), 1, 100, null);
        assertEquals(List.of("A", "B"), codes(after));
        assertFalse(state.isRemoved("B", 100));
        assertTrue(state.isRemoved("B", 100 + FLICKER_GRACE_MS));
        state.cleanupRemoved(100 + FLICKER_GRACE_MS);
        assertEquals(List.of("A"), codes(state.update(snap(1, 30, "A"), 1, 5_000, null)));
    }

    @Test
    void 새_기준의_첫_답은_통째로_바꾼다() {
        state.update(snap(1, 30, "A"), 1, 0, null);
        assertEquals(List.of("B"), codes(state.update(snap(2, 30, "B"), 2, 10, null)));
        assertFalse(state.isRemoved("A", 99_999));
    }

    @Test
    void 무더기로_생긴_방은_잠깐_붙잡되_내_방은_바로() {
        state.update(snap(1, 30), 1, 0, null);
        Snapshot burst = snap(1, 30, "B", "C", "D", "E", "F", "G", "M");
        assertEquals(List.of("M"), codes(state.update(burst, 1, 100, "M")));
        assertEquals(1, state.update(burst, 1, 100 + NEW_ROOM_HOLD_MS - 1, "M").size());
        assertEquals(7, state.update(burst, 1, 100 + NEW_ROOM_HOLD_MS, "M").size());
    }

    @Test
    void 스크롤로_늘어난_범위와_적은_수의_새_방은_바로() {
        state.update(snap(1, 30), 1, 0, null);
        assertEquals(2, state.update(snap(1, 30, "A", "B"), 1, 100, null).size());
        assertEquals(9, state.update(snap(1, 100, "A", "B", "C", "D", "E", "F", "G", "H", "I"), 1, 200, null).size());
    }
}
