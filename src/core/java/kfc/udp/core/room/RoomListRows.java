package kfc.udp.core.room;

import java.util.ArrayList;
import java.util.List;
import kfc.udp.core.room.PublicRoomBrowser.RoomEntry;

/** 방 목록의 줄 구성 — 내가 지정한 채널·태그별 제목 줄과 그 아래 방 줄. 스크롤 단위는 줄이고, 제목 줄은 방 줄보다 낮다. */
public final class RoomListRows {

    private RoomListRows() {}

    /** 제목 줄 표지 — 화면이 번역해 그린다. 이름에는 제어 문자가 못 들어가서 태그·채널 이름과 겹치지 않는다. */
    public static final String NO_MATCH = "\n", UNSPECIFIED = "\n\n";

    /** header 가 null 이면 방 줄, 아니면 제목 줄("" = 미지정 구분선, 글자 없이 선만). */
    public record Line(String header, List<RoomEntry> rooms) {
        public boolean isHeader() {
            return header != null;
        }
    }

    /**
     * {@link RoomListFilter#filter} 순서의 방을 줄로 나눈다. 방이 없는 항목은 제목도 없다. 필터가 비었으면 선을 긋지 않는다.
     * 필터에 걸리는 방이 하나도 없이 미지정 방만 있으면 그렇다는 안내 줄과 이름 붙은 선을 먼저 둔다(걸린 것처럼 보이지 않게).
     */
    public static List<Line> build(List<RoomEntry> rooms, List<String> tags, List<String> streamers, int cols) {
        List<Line> out = new ArrayList<>();
        int named = streamers.size() + tags.size(), i = 0;
        boolean headed = false;
        if (named == 0) { // 지정한 채널·태그가 없으면 나눌 제목이 없다 — 묶음마다 줄을 끊으면 빈칸만 남는다
            for (; i < rooms.size(); i += cols) out.add(new Line(null, rooms.subList(i, Math.min(rooms.size(), i + cols))));
            return out;
        }
        while (i < rooms.size()) {
            int group = RoomListFilter.group(rooms.get(i).channel(), tags, streamers);
            int end = i + 1;
            while (end < rooms.size() && RoomListFilter.group(rooms.get(end).channel(), tags, streamers) == group) end++;
            if (group < named) {
                out.add(new Line(group < streamers.size() ? streamers.get(group) : tags.get(group - streamers.size()), List.of()));
                headed = true;
            } else if (group > named && headed) {
                out.add(new Line("", List.of()));
            } else if (group > named) {
                out.add(new Line(NO_MATCH, List.of()));
                out.add(new Line(UNSPECIFIED, List.of()));
            }
            for (; i < end; i += cols) out.add(new Line(null, rooms.subList(i, Math.min(end, i + cols))));
            i = end;
        }
        return out;
    }

    /** 맨 끝까지 내렸을 때의 첫 줄 — 그 줄부터 끝까지가 높이 avail 에 들어간다. */
    public static int maxScroll(List<Line> lines, int avail, int headerH, int rowH) {
        int used = 0;
        for (int i = lines.size() - 1; i >= 0; i--) {
            used += lines.get(i).isHeader() ? headerH : rowH;
            if (used > avail) return Math.min(i + 1, lines.size() - 1);
        }
        return 0;
    }
}
