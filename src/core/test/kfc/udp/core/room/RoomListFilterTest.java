package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import kfc.udp.core.TestEnv;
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
        return new RoomEntry(code, title, "Host" + code, "", false, 1, 8, "1.7.5", hostUuid, "", 0, openedAt, false, false);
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
