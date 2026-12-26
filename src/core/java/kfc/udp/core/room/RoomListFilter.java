package kfc.udp.core.room;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.moderation.BanList;
import kfc.udp.core.room.PublicRoomBrowser.RoomEntry;

/** 공개 방 목록에 무엇을 어떤 순서로 보여 줄지 — 채널·버전 숨기기·방송 필터·차단·검색어. */
public final class RoomListFilter {

    private RoomListFilter() {}

    /** 걸려 있는 조건의 수(필터 버튼에 표시) — 채널, 방송, 다른 버전 숨기기. */
    public static int activeCount() {
        return (P2PConfig.seesAllRooms() ? 0 : 1)
                + (P2PConfig.getBroadcastFilter() != P2PConfig.BroadcastFilter.ALL ? 1 : 0)
                + (P2PConfig.isHideOtherVersions() ? 1 : 0);
    }

    /** [조건 초기화]로 풀 수 있는 조건(검색어·방송·버전)이 있는가. 채널은 다른 사람과 맞춰 둔 내 설정이라 풀지 않는다. */
    public static boolean resettable(String query) {
        return !query.isBlank() || P2PConfig.getBroadcastFilter() != P2PConfig.BroadcastFilter.ALL || P2PConfig.isHideOtherVersions();
    }

    /** 열린 순서(같으면 코드) — 새로 받아도 자리가 흔들리지 않게. */
    public static List<RoomEntry> sorted(Collection<RoomEntry> rooms) {
        return rooms.stream().sorted(Comparator.comparingLong(RoomEntry::openedAtMs).thenComparing(RoomEntry::code)).toList();
    }

    /** 목록에서의 묶음 순번: 내 스트리머 채널(입력 순) → 내 태그(입력 순) → 그 밖(필터가 비었을 때) → 미지정. */
    static int group(String channel, List<String> tags, List<String> streamers) {
        int s = P2PConfig.streamerRank(channel, streamers);
        if (s != Integer.MAX_VALUE) return s;
        int t = P2PConfig.tagRank(channel, tags);
        if (t != Integer.MAX_VALUE) return streamers.size() + t;
        return streamers.size() + tags.size() + (P2PConfig.isUnspecifiedRoom(channel) ? 1 : 0);
    }

    public static List<RoomEntry> filter(List<RoomEntry> all, String query, String myUuid) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<String> mine = P2PConfig.getWatchChannels();
        boolean seesAll = P2PConfig.seesAllRooms(); // 기본 채널뿐 = 태그 없음 → 모든 태그의 방
        List<String> myStreamer = P2PConfig.getWatchStreamerChannels();
        boolean hideOtherVersions = P2PConfig.isHideOtherVersions();
        P2PConfig.BroadcastFilter broadcast = P2PConfig.getBroadcastFilter();
        return all.stream()
                .filter(r -> seesAll || P2PConfig.isUnspecifiedRoom(r.channel()) || P2PConfig.roomVisible(r.channel(), mine, myStreamer))
                .filter(r -> !P2PConfig.isStreamerOnlyRoom(r.channel()) || P2PConfig.streamerRank(r.channel(), myStreamer) != Integer.MAX_VALUE)
                .filter(r -> !hideOtherVersions || r.joinable())
                .filter(r -> switch (broadcast) {
                    case ALL -> true;
                    case ALLOWED_ONLY -> P2PConfig.isBroadcastTagged(r.channel());
                    case DISALLOWED_ONLY -> !P2PConfig.isBroadcastTagged(r.channel());
                })
                .filter(r -> !BanList.isPlayerBanned(r.hostUuid()))
                .filter(r -> !BanList.isBannedIn(r.bannedHashes(), r.code(), myUuid))
                .filter(r -> q.isEmpty() || r.title().toLowerCase(Locale.ROOT).contains(q) || r.hostNickname().toLowerCase(Locale.ROOT).contains(q))
                // 묶음 순서, 채널 묶음 안에서는 내 태그에 걸리는 방이 먼저 — 안정 정렬이라 나머지는 받은 순서(열린 순서) 그대로
                .sorted(Comparator.<RoomEntry>comparingInt(r -> group(r.channel(), mine, myStreamer))
                        .thenComparingInt(r -> P2PConfig.tagRank(r.channel(), mine)))
                .toList();
    }
}
