package kfc.udp.client;
import kfc.udp.core.moderation.BanList;

//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
//?}

import java.util.UUID;
import kfc.udp.core.room.Ranks;

/**
 * 모드 제작자·서포터 표시 — 제작자는 하늘색 " 🛠", 서포터는 금색 " 💬"을 이름 뒤에 붙인다. 붙이는 방식은 이 클래스 하나로 통일한다.
 * <p>
 * 스코어보드 팀 suffix 대신 플레이어 표시 이름(getDisplayName) 자체에 붙인다(mixin.DevNameMixin) — 채팅, 입장·퇴장,
 * 사망 메시지, /say, 머리 위 이름표가 전부 이 이름을 쓴다. 탭 목록은 따로 받는 이름이라 같은 표시 이름을 그대로
 * 넘긴다(mixin.DevBadgeMixin). 팀으로 하면 한 사람은 팀 하나에만 들 수 있어 월드의 팀 구성을 깨고, /team으로
 * 떼어지거나 목록에 보인다 — 표시 이름에 넣으면 명령어 쪽에선 닉네임과 한 덩어리로만 보인다.
 * <p>
 * UUID는 Mojang 인증 값이라 온라인 모드 방에선 흉내 낼 수 없다. 이 클래스는 mixin 패키지 밖에 둔다 — mixin 패키지
 * 안의 클래스는 일반 클래스처럼 불러 쓸 수 없다.
 * <p>
 * 실제 UUID 목록은 더 이상 여기 하드코딩돼 있지 않다 — {@link kfc.udp.core.room.Roles}가
 * mc-signaling에서 받아온다(그쪽 클래스 주석 참고). 이 클래스는 그 목록을 이름 표시용으로
 * 소비하는 자리만 그대로 유지한다.
 */
public final class DevBadge {


    private DevBadge() {}

    /** 이름에 배지가 붙는 대상 전체 — 개발자·서포터·방송인·방장. hasPerk와 달리 방 정원 특혜는 안 준다. */
    public static boolean shouldDecorate(UUID id) {
        // instant-p2p 방에 있을 때만 — 싱글플레이·바닐라 LAN·일반 서버에서는 배지를 아예 만들지 않는다
        return Ranks.inP2pSession() && viaTunnelOrHost(id) && (Ranks.suffix(id) != null || isHostPlayer(id));
    }

    /** 지금 이 클라이언트 기준으로 이 UUID가 방장인지 — kfc.udp.client.room.RoomHosting.currentHostUuid 클래스 주석 참고. */
    public static boolean isHostPlayer(UUID id) {
        return id != null && id.equals(kfc.udp.client.room.RoomHosting.currentHostUuid());
    }

    /**
     * 지금 실제로 instant-p2p로 통신 중인지 — 내가 Custom Room으로 방을 열었거나(kfc.udp.core.room.HostRoom.isRoomActive),
     * 커스텀 방에 접속자로 들어간 상태(QuicBridge.getActiveConnectionUsesRelay)일 때만 true다.
     * <p>
     * DevNameMixin/DevBadgeMixin이 이걸로 표시 여부를 가른다 — 이게 없으면 그냥 연 싱글플레이·LAN이나 이 모드와
     * 무관한 일반 서버에서도 UUID만 맞으면 배지가 붙어버린다(이름표·채팅은 클라이언트가 접속한 모든 서버에서,
     * 탭 목록은 호스팅 중인 통합 서버라면 전부 이 검사를 거치기 때문).
     */
    /**
     * 이 플레이어가 instant-p2p 터널로 들어온 사람(또는 방장 본인)인지 — <b>방장 쪽에서만</b> 가른다. 방을 열어 둔 PC 에는 같은 월드로 바닐라 LAN 포트를 통해 직접 들어온 사람도 있는데,
     * 그 사람은 이 모드의 접속이 아니므로 역할 배지(이름표·채팅·탭 목록)도, 방장 쪽 등급 목록에 실리는 것도 없어야 한다. 터널로 온 사람은 로그인 때 터널 포트가 등록돼 있다
     * (BanList.connectionTypeOf != null). 접속자 쪽(방장이 아님)은 방장이 보낸 등급 목록이 이미 걸러 놓았으니 그대로 둔다.
     */
    public static boolean viaTunnelOrHost(UUID id) {
        if (!kfc.udp.core.room.HostRoom.isRoomActive()) return true;
        return isHostPlayer(id) || kfc.udp.core.moderation.BanList.connectionTypeOf(id) != null;
    }

    //? if >=26.1 {
    /*// 역할 색 — 이름 뒤 배지와 ESC 화면 표기가 같은 색을 쓰게 한다.
    public static ChatFormatting roleColor(UUID id) {
        String suffix = Ranks.suffix(id);
        if (suffix == null) return ChatFormatting.WHITE;
        return switch (suffix) {
            case "dev" -> ChatFormatting.AQUA;
            case "supporter" -> ChatFormatting.GOLD;
            default -> ChatFormatting.RED;
        };
    }

    public static Component decorate(UUID id, Component name) {
        if (!Ranks.inP2pSession() || !viaTunnelOrHost(id)) return name; // 배지를 그리는 모든 곳(이름표·채팅·탭·차단 화면 제목)이 여기를 지난다 — instant-p2p 방이 아니면, 그리고 터널이 아니라 LAN 으로 직접 들어온 사람이면 붙이지 않는다
        // 방장이면 등급 배지 대신 방장 표시 하나만 — 등급자가 자기 방을 열었을 때 둘 다 붙어
        // 지저분해 보이는 걸 막는다(예: 개발자가 방장이면 "🛠 📶"가 아니라 "📶"만).
        if (isHostPlayer(id)) return name.copy().append(Component.literal(" 📶").withStyle(ChatFormatting.GREEN));
        String suffix = Ranks.suffix(id);
        if (suffix == null) return name;
        return name.copy().append(Component.literal(" " + Ranks.emoji(suffix)).withStyle(roleColor(id)));
    }
    *///?} else {
    /** 역할 색 — 이름 뒤 배지와 ESC 화면 표기가 같은 색을 쓰게 한다. */
    public static Formatting roleColor(UUID id) {
        String suffix = Ranks.suffix(id);
        if (suffix == null) return Formatting.WHITE;
        return switch (suffix) {
            case "dev" -> Formatting.AQUA;
            case "supporter" -> Formatting.GOLD;
            default -> Formatting.RED;
        };
    }

    public static Text decorate(UUID id, Text name) {
        if (!Ranks.inP2pSession() || !viaTunnelOrHost(id)) return name; // 배지를 그리는 모든 곳(이름표·채팅·탭·차단 화면 제목)이 여기를 지난다 — instant-p2p 방이 아니면, 그리고 터널이 아니라 LAN 으로 직접 들어온 사람이면 붙이지 않는다
        // 방장이면 등급 배지 대신 방장 표시 하나만 — 등급자가 자기 방을 열었을 때 둘 다 붙어
        // 지저분해 보이는 걸 막는다(예: 개발자가 방장이면 "🛠 📶"가 아니라 "📶"만).
        if (isHostPlayer(id)) return name.copy().append(Text.literal(" 📶").formatted(Formatting.GREEN));
        String suffix = Ranks.suffix(id);
        if (suffix == null) return name;
        return name.copy().append(Text.literal(" " + Ranks.emoji(suffix)).formatted(roleColor(id)));
    }
    //?}
}
