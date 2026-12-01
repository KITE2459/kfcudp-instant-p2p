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

    /** 열린 순서(같으면 코드) — 새로 받아도 자리가 흔들리지 않게. */
    public static List<RoomEntry> sorted(Collection<RoomEntry> rooms) {
        return rooms.stream().sorted(Comparator.comparingLong(RoomEntry::openedAtMs).thenComparing(RoomEntry::code)).toList();
    }

    public static List<RoomEntry> filter(List<RoomEntry> all, String query, String myUuid) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<String> mine = P2PConfig.getChannels();
        boolean mineAnd = P2PConfig.isChannelAnd();
        boolean seesAll = P2PConfig.seesAllRooms(); // 기본 채널뿐 = 태그 없음 → 모든 태그의 방
        List<String> myStreamer = P2PConfig.getStreamerChannels();
        boolean hideOtherVersions = P2PConfig.isHideOtherVersions();
        P2PConfig.BroadcastFilter broadcast = P2PConfig.getBroadcastFilter();
        return all.stream()
                .filter(r -> seesAll || P2PConfig.roomVisible(r.channel(), r.channelAnd(), mine, mineAnd, myStreamer))
                .filter(r -> !hideOtherVersions || r.sameVersion())
                .filter(r -> switch (broadcast) {
                    case ALL -> true;
                    case ALLOWED_ONLY -> P2PConfig.isBroadcastTagged(r.channel());
                    case DISALLOWED_ONLY -> !P2PConfig.isBroadcastTagged(r.channel());
                })
                .filter(r -> !BanList.isPlayerBanned(r.hostUuid()))
                .filter(r -> !BanList.isBannedIn(r.bannedHashes(), r.code(), myUuid))
                .filter(r -> q.isEmpty() || r.title().toLowerCase(Locale.ROOT).contains(q) || r.hostNickname().toLowerCase(Locale.ROOT).contains(q))
                .toList();
    }
}
