package kfc.udp.core.streamer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import kfc.udp.core.config.P2PConfig;

/** 스트리머 검색 목록의 줄과 ↑↓ 로 고르는 순서. 그리기·입력은 클라이언트의 {@code StreamerDropdown}. */
public final class StreamerPicker {

    /** 검색 결과는 이만큼까지(그 뒤에 "직접 입력" 한 줄). */
    public static final int MAX_RESULTS = 5;

    /** 검색 목록 한 줄 — direct 면 "직접 입력" 줄(목록에 없는 이름을 그대로 넣는다). */
    public record Row(String name, String id, int sameNameCount, boolean direct) {}

    private StreamerPicker() {}

    public static List<Row> rows(String query, List<StreamerSearch.Hit> found) {
        List<Row> out = new ArrayList<>();
        for (StreamerSearch.Hit h : found) {
            if (out.size() >= MAX_RESULTS) break;
            out.add(new Row(h.channelName(), h.channelId(), h.sameNameCount(), false));
        }
        String name = P2PConfig.cleanStreamerChannel(query.startsWith("@") ? query.substring(1) : query);
        boolean listed = out.stream().anyMatch(r -> P2PConfig.sameStreamerChannel(r.name(), name));
        if (!name.isEmpty() && !listed) out.add(new Row(name, null, 0, true));
        return out;
    }

    /** 아직 넣지 않은 첫 줄, 없으면 -1. */
    public static int first(List<Row> rows, Predicate<String> isAdded) {
        for (int i = 0; i < rows.size(); i++) if (!isAdded.test(rows.get(i).name())) return i;
        return -1;
    }

    /** {@code from}(-1 = 없음)에서 {@code dir} 방향의 다음 고를 수 있는 줄(끝에서 돈다). 없으면 {@code from}. */
    public static int move(List<Row> rows, Predicate<String> isAdded, int from, int dir) {
        int n = rows.size();
        if (n == 0) return from;
        int i = from < 0 ? (dir > 0 ? -1 : 0) : from;
        for (int k = 0; k < n; k++) {
            i = Math.floorMod(i + dir, n);
            if (!isAdded.test(rows.get(i).name())) return i;
        }
        return from;
    }
}
