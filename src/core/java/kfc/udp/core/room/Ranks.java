package kfc.udp.core.room;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.quic.QuicBridge;

/**
 * 방 안에서의 등급(개발자 3 &gt; 서포터 2 &gt; 방송인 1 &gt; 무등급 0)과 거기 딸린 판단. 접속자는 방장이 내려준 목록을, 방장은(그리고 목록을 받기 전에는) 서명된
 * {@link Roles} 사본을 본다. 등급 순서는 여기 한 곳에만 둔다.
 */
public final class Ranks {

    /** 개발자·서포터의 인원 제한 무시 같은 특혜를 켜 둘지. */
    public static final boolean PERKS_ENABLED = true;

    private static volatile Map<UUID, Integer> pushed = Map.of();
    /** 목록을 한 번이라도 받았는가 — "등급자가 없는 방"(빈 목록)과 "아직 못 받음"을 구분한다. */
    private static volatile boolean received = false;

    private Ranks() {}

    /** 접속자: 방장이 내려준 목록. 키가 없으면 0. */
    public static void receive(Map<UUID, Integer> ranks) {
        pushed = ranks;
        received = true;
    }

    /** 접속이 끊기면 다음 방에서 남의 등급을 물려 쓰지 않게 비운다. */
    public static void clear() {
        pushed = Map.of();
        received = false;
    }

    /** "dev" | "supporter" | "streamer" | null. */
    public static String suffix(UUID id) {
        if (id == null) return null;
        if (received && !HostRoom.isRoomActive()) { // 방장은 판정 주체라 항상 자기 사본
            return switch (pushed.getOrDefault(id, 0)) {
                case 3 -> "dev";
                case 2 -> "supporter";
                case 1 -> "streamer";
                default -> null;
            };
        }
        if (Roles.isDev(id)) return "dev";
        if (Roles.isSupporter(id)) return "supporter";
        if (Roles.isStreamer(id)) return "streamer";
        return null;
    }

    public static int priority(UUID id) {
        String s = suffix(id);
        return s == null ? 0 : switch (s) {
            case "dev" -> 3;
            case "supporter" -> 2;
            default -> 1;
        };
    }

    public static boolean hasPerk(UUID id) {
        return PERKS_ENABLED && priority(id) >= 2;
    }

    /**
     * 방송인(등급 1)의 이 방 안 권한 조건: 방송 허용 + 방장이 건 스트리머 채널이 이 방송인의 채널 이름과 같다. 이름은 서버가 서명한 값이라 본인이 말한 값이 아니다.
     */
    public static boolean streamerEntitled(UUID id) {
        return GuestRoom.isBroadcastAllowedHere() && P2PConfig.streamerListHas(GuestRoom.roomStreamerChannelHere(), Roles.streamerName(id));
    }

    /** 지금 방에서 실제로 먹히는 등급 — 방장은 최상위, 권한 조건이 안 되는 방송인은 0. 화면 표시용이고 실제 차단은 방장이 다시 판정한다. */
    public static int effectivePriority(UUID id, boolean isHost, int hostPriority) {
        if (isHost) return hostPriority;
        int p = priority(id);
        return p == 1 && !streamerEntitled(id) ? 0 : p;
    }

    /** 방장이 접속자들에게 내려보내는 목록 — 등급 0과 배지를 달지 않는 사람은 뺀다. */
    public static Map<UUID, Integer> rankMap(List<UUID> online, Predicate<UUID> shown) {
        Map<UUID, Integer> out = new LinkedHashMap<>();
        for (UUID id : online) {
            int rank = shown.test(id) ? priority(id) : 0;
            if (rank > 0) out.put(id, rank);
        }
        return out;
    }

    /** instant-p2p 방에 있는가(방장이거나 터널로 들어온 접속자). */
    public static boolean inP2pSession() {
        return HostRoom.isRoomActive() || QuicBridge.getActiveConnectionUsesRelay() != null;
    }

    public static String messageKey(UUID id) {
        String s = suffix(id);
        return s == null ? null : "instant-p2p.msg.you_are_" + s;
    }

    /** ESC 화면의 역할 표기 — instant-p2p 방에서만. */
    public static String pauseKey(UUID id) {
        String s = inP2pSession() ? suffix(id) : null;
        return s == null ? null : "instant-p2p.pause.role_" + s;
    }

    /** 이름 뒤에 붙는 배지. */
    public static String emoji(String suffix) {
        return switch (suffix) {
            case "dev" -> "🛠";
            case "supporter" -> "💬";
            default -> "🎧";
        };
    }

    /** 배지 색(ARGB) — 바닐라 AQUA·GOLD·RED 와 같은 값. */
    public static int argb(String suffix) {
        return switch (suffix) {
            case "dev" -> 0xFF55FFFF;
            case "supporter" -> 0xFFFFAA00;
            default -> 0xFFFF5555;
        };
    }
}
