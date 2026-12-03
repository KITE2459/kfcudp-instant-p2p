package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Set;
import java.util.UUID;
import kfc.udp.core.TestEnv;
import kfc.udp.core.moderation.BanList;
import kfc.udp.core.moderation.LoginGate;
import kfc.udp.core.moderation.WhiteList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 개발자(roles.json, 서버 서명)는 화이트리스트를 무시하고 어떤 방에도 들어간다 — 밴·추방·정원은 그대로 적용된다. */
class RolesLoginGateTest {

    private static final class Room implements LoginGate.Room {
        @Override public boolean isHost(UUID id, String name) { return false; }
        @Override public void refreshRoles() {}
        @Override public boolean hasPerk(UUID id) { return false; }
        @Override public int countedPlayers() { return 0; }
    }

    private final Room room = new Room();
    private final SocketAddress addr = new InetSocketAddress("127.0.0.1", 40124);

    @BeforeEach
    void 준비() {
        TestEnv.install();
        BanList.load();
        for (BanList.BannedEntry e : BanList.listBannedPlayers()) BanList.pardonPlayerByUuid(e.uuid());
        WhiteList.load();
        Roles.testSetDev(Set.of());
    }

    @AfterEach
    void 정리() {
        WhiteList.setEnabled(false);
        Roles.testSetDev(Set.of());
    }

    @Test
    void 화이트리스트에_없으면_거절() {
        WhiteList.setEnabled(true);
        LoginGate.Refusal r = LoginGate.check(UUID.randomUUID(), "Alice", addr, room);
        assertEquals("instant-p2p.msg.not_whitelisted", r.key());
    }

    @Test
    void 개발자는_화이트리스트가_켜져도_통과() {
        WhiteList.setEnabled(true);
        UUID dev = UUID.randomUUID();
        Roles.testSetDev(Set.of(dev));
        assertNull(LoginGate.check(dev, "DevUser", addr, room));
    }

    @Test
    void 개발자라도_밴은_그대로_적용() {
        WhiteList.setEnabled(true);
        UUID dev = UUID.randomUUID();
        Roles.testSetDev(Set.of(dev));
        BanList.banPlayer(dev.toString(), "DevUser", "사유");
        assertEquals("msg.login_banned", LoginGate.check(dev, "DevUser", addr, room).key());
    }
}
