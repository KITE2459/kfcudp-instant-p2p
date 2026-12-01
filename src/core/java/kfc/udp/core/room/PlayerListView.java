package kfc.udp.core.room;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import kfc.udp.core.moderation.BanList;
import kfc.udp.core.moderation.BanList.BannedEntry;
import kfc.udp.core.signaling.MojangLookup;

/** 신고/차단 화면에 올릴 사람과 순서, 이름 검색. */
public final class PlayerListView {

    private PlayerListView() {}

    /** {@code onlineUuids} 는 지금 방에 있는 사람(방 밖 화면에서는 비어 있다). */
    public record View(List<BannedEntry> entries, Set<String> onlineUuids) {}

    private static Set<String> uuids(Stream<BannedEntry> s) {
        return s.map(BannedEntry::uuid).collect(Collectors.toSet());
    }

    /** 방 안: 지금 접속한 사람 → 이 접속 동안 같이 있다가 나간 사람 → 그 밖에 차단해 둔 사람(이름순). */
    public static View inRoom() {
        List<BannedEntry> live = SessionRoster.online();
        Set<String> liveUuids = uuids(live.stream());
        List<BannedEntry> seen = SessionRoster.offline(liveUuids);
        Set<String> shown = uuids(Stream.concat(live.stream(), seen.stream()));
        List<BannedEntry> banned = BanList.listBannedPlayers().stream()
                .filter(e -> !shown.contains(e.uuid()))
                .sorted(Comparator.comparing(BannedEntry::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new View(Stream.of(live, seen, banned).flatMap(List::stream).toList(), liveUuids);
    }

    /** 방 밖: 차단한 사람 → 최근에 같이 플레이한(차단 안 한) 사람 — 방을 나온 뒤에도 신고·차단할 수 있게. */
    public static View blockedAndRecent() {
        List<BannedEntry> banned = BanList.listBannedPlayers();
        return new View(Stream.concat(banned.stream(), SessionRoster.offline(uuids(banned.stream())).stream()).toList(), Set.of());
    }

    /** 검색어가 든 닉네임만(대소문자 무시). 목록에 없는 이름이면 모장에서 찾은 계정을 보여 준다(차단용). */
    public static List<BannedEntry> search(List<BannedEntry> all, String query, long queryChangedAt) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return all;
        List<BannedEntry> hit = all.stream().filter(e -> e.name().toLowerCase(Locale.ROOT).contains(q)).toList();
        if (hit.isEmpty()) {
            BannedEntry m = MojangLookup.find(query, queryChangedAt);
            if (m != null) return List.of(m);
        }
        return hit;
    }
}
