package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import kfc.udp.core.TestEnv;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.moderation.BanList;
import kfc.udp.core.room.PublicRoomBrowser.RoomEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RoomListFilterTest {

    @BeforeEach
    void 준비() {
        TestEnv.install();
        BanList.load();
    }

    private static RoomEntry room(String code, String title, long openedAt, String hostUuid) {
        return new RoomEntry(code, title, "Host" + code, "", 1, 8, "1.7.5", hostUuid, "", 0, openedAt, false, false);
    }

    private static RoomEntry in(String code, String channel, long openedAt) {
        return new RoomEntry(code, code, "h", channel, 1, 8, "1.7.5", "u", "", 0, openedAt, false, false);
    }

    @Test
    void 채널은_입력_순으로_묶고_미지정은_맨_뒤_다른_채널은_숨긴다() {
        P2PConfig.setWatch("마 플,Potato");
        try {
            List<RoomEntry> all = RoomListFilter.sorted(List.of(in("N", "broadcast", 1), in("P", "potato", 2),
                    in("X", "other", 3), in("M2", "마플", 5), in("M1", "마플,streamer=a", 4)));
            List<RoomEntry> seen = RoomListFilter.filter(all, "", "me");
            assertEquals(List.of("M1", "M2", "P", "N"), seen.stream().map(RoomEntry::code).toList());
            List<RoomListRows.Line> lines = RoomListRows.build(seen, P2PConfig.getWatchChannels(), 2);
            assertEquals(java.util.Arrays.asList("마 플", null, "Potato", null, "", null), lines.stream().map(RoomListRows.Line::header).toList());
            assertEquals(2, lines.get(1).rooms().size());
            assertEquals(0, RoomListRows.maxScroll(lines, 3 * 10 + 3 * 30, 10, 30));
            assertEquals(1, RoomListRows.maxScroll(lines, 3 * 10 + 3 * 30 - 1, 10, 30));
        } finally {
            P2PConfig.setWatch("");
        }
    }

    @Test
    void 검색_채널이_없으면_미지정_방만_선_없이() {
        List<RoomEntry> seen = RoomListFilter.filter(List.of(in("A", "마플", 1), in("B", "", 2)), "", "me");
        assertEquals(List.of("B"), seen.stream().map(RoomEntry::code).toList());
        assertFalse(RoomListRows.build(seen, List.of(), 2).get(0).isHeader());
    }

    @Test
    void 열린_순서_다음은_코드_순() {
        List<RoomEntry> out = RoomListFilter.sorted(List.of(room("B", "", 2, "u"), room("C", "", 1, "u"), room("A", "", 2, "u")));
        assertEquals(List.of("C", "A", "B"), out.stream().map(RoomEntry::code).toList());
    }

    @Test
    void 차단한_방장의_방은_빠지고_검색어는_제목과_방장_이름() {
        String banned = "11111111-1111-1111-1111-111111111111";
        BanList.banPlayer(banned, "x", "r");
        try {
            List<RoomEntry> all = List.of(room("A", "광산 방", 1, "u"), room("B", "건축", 2, banned));
            assertEquals(1, RoomListFilter.filter(all, "", "me").size());
            assertEquals(1, RoomListFilter.filter(all, " 광산 ", "me").size());
            assertEquals(1, RoomListFilter.filter(all, "hosta", "me").size());
            assertEquals(0, RoomListFilter.filter(all, "건축", "me").size());
        } finally {
            BanList.pardonPlayerByUuid(banned);
        }
    }
}
