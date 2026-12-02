package kfc.udp.client.gui.room;

import kfc.udp.core.moderation.BanList;
//? if >=26.1 {
/*import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.text.Text;
//?}

/**
 * 차단 목록·방 안 플레이어 목록의 한 줄(BanList.BannedEntry)에 대한 판단 — 누가 방장인지, 강퇴할 수 없는 대상인지(면역), 그 표시의 아이콘·색·툴팁,
 * 내 등급. 화면(BlockedPlayersScreen)은 칸 배치·그리기·입력만 맡는다. 게임 객체는 내 등급을 읽는 곳과 툴팁 글자에서만 쓴다.
 */
final class BlockedEntries {
    private BlockedEntries() {
    }

    static java.util.UUID entryUuid(BanList.BannedEntry e) {
        return java.util.UUID.fromString(e.uuid());
    }

    static boolean isHostEntry(BanList.BannedEntry e) {
        return kfc.udp.client.DevBadge.isHostPlayer(entryUuid(e));
    }

    /**
     * 이 대상은 내가 강퇴할 수 없는지 — 방장이거나(방장은 그 방의 서버 자체라 누구도 못 내보낸다),
     * 상대 등급이 내 등급 이상일 때. 뒤쪽은 서버(방장)의 {@code ExpelManager.handleRequest}가 쓰는
     * {@code senderPriority <= priority(target)}와 같은 기준이다 — 화면과 실제가 어긋나면 눌러도
     * 아무 일이 안 일어나는 버튼이 생긴다. 이런 대상엔 강퇴 버튼 대신 이유를 알려주는 표시를 박는다.
     */
    static boolean isImmune(BanList.BannedEntry e) {
        if (!kfc.udp.core.room.Ranks.inP2pSession()) return false; // 면역·역할 표시는 instant-p2p 방에서만
        return isHostEntry(e)
                || myPriority() <= kfc.udp.core.room.Ranks.priority(entryUuid(e));
    }

    /** 면역 표시의 아이콘 — 방장은 📶, 등급자는 이름 뒤에 붙는 것과 같은 배지(DevBadge.decorate). */
    static String immuneGlyph(BanList.BannedEntry e) {
        if (isHostEntry(e)) return "📶";
        return kfc.udp.core.room.Ranks.emoji(kfc.udp.core.room.Ranks.suffix(entryUuid(e)));
    }

    /** 면역 표시의 색 — DevBadge.decorate의 역할별 색(초록/하늘/금/빨강)과 똑같이 맞춘다. */
    static int immuneColor(BanList.BannedEntry e) {
        if (isHostEntry(e)) return 0xFF55FF55;
        return kfc.udp.core.room.Ranks.argb(kfc.udp.core.room.Ranks.suffix(entryUuid(e)));
    }

    /** 면역 표시 툴팁 — "호스트는/개발자는/… 강퇴할 수 없습니다". */
    //? if >=26.1 {
    /*static java.util.List<Component> immuneTooltip(BanList.BannedEntry e) {
        if (isHostEntry(e)) return tooltipLines("instant-p2p.online_players.host_tooltip");
        return tooltipLines("instant-p2p.online_players.immune_tooltip",
                Component.translatable(roleNameKey(e)));
    }
    *///?} else {
    static java.util.List<Text> immuneTooltip(BanList.BannedEntry e) {
        if (isHostEntry(e)) return tooltipLines("instant-p2p.online_players.host_tooltip");
        return tooltipLines("instant-p2p.online_players.immune_tooltip",
                Text.translatable(roleNameKey(e)));
    }
    //?}

    static String roleNameKey(BanList.BannedEntry e) {
        return "instant-p2p.role." + kfc.udp.core.room.Ranks.suffix(entryUuid(e));
    }

    /** 내 등급 — 0이면(무등급) 강퇴 버튼도, 제목·안내 문구의 "스트리머 보호 활성" 표시도 안 뜬다.
     * ExpelManager.effectivePriority와 같은 기준이라 <b>방송 비허용 방에 들어간 방송인은 여기서
     * 0이 되어</b> 화면이 통째로 일반 유저와 똑같아진다(제목 접미사·강퇴 열 전부 사라짐).
     * static — 생성자의 super() 호출(제목 결정)에서도 써야 한다. */
    //? if >=26.1 {
    /*static int myPriority() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        return mc.player != null ? kfc.udp.client.moderation.ExpelManager.effectivePriority(mc.player.getUUID()) : 0;
    }
    *///?} else {
    static int myPriority() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        return mc.player != null ? kfc.udp.client.moderation.ExpelManager.effectivePriority(mc.player.getUuid()) : 0;
    }
    //?}

    // 손으로 그린 버튼이라 위젯 툴팁이 아니라 직접 그려야 한다 — ConfirmPopup의 "그 외 n명" 호버
    // 툴팁과 같은 API. "\n"으로 줄바꿈된 번역문을 줄 단위로 쪼개 그대로 넘긴다(자동 줄바꿈 없음).
    //? if >=26.1 {
    /*static java.util.List<Component> tooltipLines(String key, Object... args) {
        return java.util.Arrays.stream(Component.translatable(key, args).getString().split("\n"))
                .<Component>map(Component::literal).toList();
    }
    *///?} else {
    static java.util.List<Text> tooltipLines(String key, Object... args) {
        return java.util.Arrays.stream(Text.translatable(key, args).getString().split("\n"))
                .<Text>map(Text::literal).toList();
    }
    //?}
}
