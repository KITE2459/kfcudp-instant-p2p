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

    @Test
    void 열린_순서_다음은_코드_순() {
        List<RoomEntry> out = RoomListFilter.sorted(List.of(room("B", "", 2, "u"), room("C", "", 1, "u"), room("A", "", 2, "u")));
        assertEquals(List.of("C", "A", "B"), out.stream().map(RoomEntry::code).toList());
    }

    @Test
    void 채널_태그_미지정_순이고_지정자_전용_방은_지정해야_보인다() {
        RoomEntry plain = tagged("A", "", 1), second = tagged("B", "streamer=둘", 2),
                only = tagged("C", "x,streamer=하나,streameronly", 3), other = tagged("D", "z", 4),
                y = tagged("E", "y", 5), x = tagged("F", "x", 6), both = tagged("G", "x,streamer=둘", 7);
        List<RoomEntry> all = List.of(plain, second, only, other, y, x, both);
        try {
            List<RoomEntry> none = RoomListFilter.filter(all, "", "me"); // 필터가 비면 미지정만 아래로, 선 없음
            assertEquals(List.of("B", "D", "E", "F", "G", "A"), codes(none));
            assertTrue(RoomListRows.build(none, List.of(), List.of(), 2).stream().noneMatch(RoomListRows.Line::isHeader));

            // 지정이 없으면 태그 방과 미지정 방 사이에서 줄을 끊지 않는다
            assertEquals((none.size() + 1) / 2, RoomListRows.build(none, List.of(), List.of(), 2).size());

            P2PConfig.setWatch("x,y", "하나,둘,셋");
            List<RoomEntry> out = RoomListFilter.filter(all, "", "me");
            assertEquals(List.of("C", "G", "B", "F", "E", "A"), codes(out));
            assertEquals(List.of("하나", "둘", "x", "y", ""), RoomListRows.build(out, P2PConfig.getWatchChannels(), P2PConfig.getWatchStreamerChannels(), 2)
                    .stream().filter(RoomListRows.Line::isHeader).map(RoomListRows.Line::header).toList());

            P2PConfig.setWatch("없음", ""); // 걸리는 방이 없으면 안내와 이름 붙은 선
            assertEquals(List.of(RoomListRows.NO_MATCH, RoomListRows.UNSPECIFIED),
                    RoomListRows.build(RoomListFilter.filter(all, "", "me"), P2PConfig.getWatchChannels(), List.of(), 2)
                            .stream().filter(RoomListRows.Line::isHeader).map(RoomListRows.Line::header).toList());

            P2PConfig.setWatch("x", ""); // 지정자 전용 방은 태그만 맞아서는 안 보인다
            assertEquals(List.of("F", "G", "A"), codes(RoomListFilter.filter(all, "", "me")));
        } finally {
            P2PConfig.setWatch("", "");
        }
    }

    private static RoomEntry tagged(String code, String channel, long openedAt) {
        return new RoomEntry(code, code, "Host" + code, channel, 1, 8, "1.7.5", "u", "", 0, openedAt, false, false);
    }

    private static List<String> codes(List<RoomEntry> rooms) {
        return rooms.stream().map(RoomEntry::code).toList();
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
