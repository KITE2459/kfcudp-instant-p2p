package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoginGateTest {

    private static final class Room implements LoginGate.Room {
        UUID host;
        boolean perk;
        int count;

        @Override public boolean isHost(UUID id, String name) { return id.equals(host); }
        @Override public boolean hasPerk(UUID id) { return perk; }
        @Override public int countedPlayers() { return count; }
    }

    private final Room room = new Room();
    private final SocketAddress addr = new InetSocketAddress("127.0.0.1", 40123);

    @BeforeEach
    void 준비() {
        TestEnv.install();
        BanList.load();
        for (BanList.BannedEntry e : BanList.listBannedPlayers()) BanList.pardonPlayerByUuid(e.uuid());
        BanList.pardonIp("203.0.113.8");
        BanList.pardonIpPlayer("Bob");
        BanList.setRoomMaxPlayers(0);
        BanList.unregisterTunnelPort(40123);
    }

    @AfterEach
    void 정리() {
        BanList.setRoomMaxPlayers(0);
        BanList.unregisterTunnelPort(40123);
    }

    private LoginGate.Refusal check(UUID id) {
        return LoginGate.check(id, "Alice", addr, room);
    }

    @Test
    void 평범한_접속은_통과() {
        assertNull(check(UUID.randomUUID()));
    }

    @Test
    void 방장은_밴이_있어도_통과() {
        UUID id = UUID.randomUUID();
        BanList.banPlayer(id.toString(), "Alice", "x");
        room.host = id;
        assertNull(check(id));
    }

    @Test
    void 밴은_가장_먼저_거절하고_등급_새로고침을_기다리지_않는다() {
        UUID id = UUID.randomUUID();
        BanList.banPlayer(id.toString(), "Alice", "사유");
        LoginGate.Refusal r = check(id);
        assertEquals("msg.login_banned", r.key());
        assertArrayEquals(new Object[]{"사유"}, r.args());
        assertNotNull(r.fallback());
    }

    @Test
    void 터널_포트의_실제_IP로_예전_IP_밴을_본다() {
        BanList.registerTunnelPort(40123, "203.0.113.8");
        BanListTest.legacyIpBan("203.0.113.8");
        assertEquals("msg.login_ip_banned", check(UUID.randomUUID()).key());
    }

    @Test
    void IP_밴한_계정은_거절한다() {
        UUID id = UUID.randomUUID();
        BanList.banIpPlayer(id.toString(), "Bob", "y");
        assertEquals("msg.login_ip_banned", check(id).key());
    }

    @Test
    void 정원_초과는_번역_키를_그대로_쓰고_특권은_넘는다() {
        BanList.setRoomMaxPlayers(4);
        room.count = 4;
        LoginGate.Refusal r = check(UUID.randomUUID());
        assertEquals("instant-p2p.msg.room_full", r.key());
        assertNull(r.fallback(), "접두사 없이 번역 키 그대로");
        assertArrayEquals(new Object[]{4}, r.args());
        room.perk = true;
        assertNull(check(UUID.randomUUID()));
        room.perk = false;
        room.count = 3;
        assertNull(check(UUID.randomUUID()));
    }

    @Test
    void 재입장_도배는_거절() {
        UUID id = UUID.randomUUID();
        for (int i = 0; i < 6; i++) assertNull(check(id));
        assertEquals("msg.login_throttled", check(id).key());
    }
}
