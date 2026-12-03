package kfc.udp.core.moderation;

import static kfc.udp.core.moderation.BanList.*;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 로그인(LOGIN) 단계의 거절 판정 — 바닐라 {@code checkCanJoin} 에 끼워 넣는다. 여기서 거절하면 월드에 스폰되기 전에 끊기므로 참여·퇴장 채팅이 남지 않는다.
 * 마인크래프트를 모른다: 거절 사유는 {@link Refusal}(번역 키)로 돌려주고 게임 문장으로 만드는 일은 어댑터가 한다.
 * IP 는 로그에 남기지 않는다 — 방장이 로그를 그대로 공유하면 접속자의 실제 IP 가 박제된다. 닉네임만으로 충분하다.
 */
public final class LoginGate {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-ban");

    private LoginGate() {}

    /** 게임이 아는 것. */
    public interface Room {
        boolean isHost(UUID id, String name);

        /** 등급 목록(roles)을 이 순간 최신으로 — 짧게 기다릴 수 있다. */
        void refreshRoles();

        /** 정원을 무시하는 특권(제작자·서포터). */
        boolean hasPerk(UUID id);

        int countedPlayers();
    }

    /** 거절 사유 — {@code fallback} 이 null 이면 {@code key} 를 그대로 번역 키로 쓴다(접두사 없음). */
    public record Refusal(String key, String fallback, Object[] args) {
        static Refusal plain(String key, Object... args) { return new Refusal(key, null, args); }

        static Refusal of(String key, String fallback, Object... args) { return new Refusal(key, fallback, args); }
    }

    /** @return 거절 사유, 통과면 null */
    public static Refusal check(UUID id, String name, SocketAddress address, Room room) {
        // 방장(싱글플레이 오너)은 어떤 경우에도 막지 않는다
        if (room.isHost(id, name)) return null;

        String realIp = resolveRealIp(address);
        if (realIp != null) uuidToRealIp.put(id, realIp);
        if (address instanceof InetSocketAddress isa) { // 이 접속자의 통신 방식 — 터널 포트로 찾는다
            Supplier<Boolean> type = tunnelPortType.get(isa.getPort());
            if (type != null) uuidToType.put(id, type);
            else uuidToType.remove(id);
        }

        String uuid = id.toString();
        if (isPlayerBanned(uuid)) {
            LOG.info("[instant-p2p] login refused (banned): {}", name);
            return Refusal.of("msg.login_banned", "§cYou are banned: %s", getBanReason(uuid));
        }
        // 등급자에게 추방당한 상태라면 그 추방을 건 사람들이 전부 나가거나 풀어줄 때까지 재입장 자체를 막는다 — 방장은 위에서 이미 통과했다
        if (ExpelList.isExpelled(id)) {
            LOG.info("[instant-p2p] login refused (expelled): {}", name);
            return Refusal.plain("instant-p2p.msg.still_expelled");
        }
        // 개발자(roles.json, 서버 서명 확인됨)는 화이트리스트를 무시하고 들어간다 — 자기가 호스트가 아닌 어떤 방에도. 자기 주장이 아니라
        // 서버가 서명한 UUID 목록이라 클라이언트가 흉내 낼 수 없다(Roles 클래스 주석). 밴·추방·IP 밴·정원은 그대로 적용된다.
        if (!WhiteList.canJoin(uuid) && !kfc.udp.core.room.Roles.isDev(id)) {
            LOG.info("[instant-p2p] login refused (not whitelisted): {}", name);
            return Refusal.plain("instant-p2p.msg.not_whitelisted");
        }
        if (realIp != null && isIpBanned(realIp)) {
            LOG.info("[instant-p2p] login refused (ip banned): {}", name);
            return Refusal.of("msg.login_ip_banned", "§cYour IP is banned: %s", getIpBanReason(realIp));
        }
        // 밴·추방·화이트리스트·IP 밴으로 이미 거절될 사람 앞에서는 아래의 새로고침을 기다리지 않는다 — 접속을 반복해 방장의 서버 스레드를 붙들지 못하게
        if (loginTooOften(id)) {
            LOG.info("[instant-p2p] login refused (rejoining too often): {}", name);
            return Refusal.of("msg.login_throttled", "§cYou are reconnecting too often — please wait a couple of minutes");
        }
        // 아래 정원 판정과 바로 뒤에 캐시되는 탭 목록 배지가 이 순간의 등급 목록으로 결정되므로 여기서 짧게 맞춘다
        room.refreshRoles();
        // 정원 초과도 같은 지점에서 막아야 참여·퇴장 로그가 안 남는다 — 제작자·서포터는 정원을 무시한다
        int max = getRoomMaxPlayers();
        if (max > 0 && !room.hasPerk(id) && room.countedPlayers() >= max) {
            return Refusal.plain("instant-p2p.msg.room_full", max);
        }
        return null;
    }
}
