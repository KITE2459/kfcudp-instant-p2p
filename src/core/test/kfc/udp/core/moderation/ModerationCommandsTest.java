package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 원본 P2PBanManager 의 명령 동작(키·순서·거절 조건)을 게임 없이 못 박는다. */
class ModerationCommandsTest {

    private FakeGame g;
    private ModerationCommands cmd;
    private final List<String> replies = new ArrayList<>();
    private final Reply out = (key, fallback, args) -> replies.add(key);

    @BeforeEach
    void 준비() {
        TestEnv.install();
        BanList.load();
        for (BanList.BannedEntry e : BanList.listBannedPlayers()) BanList.pardonPlayerByUuid(e.uuid());
        BanList.pardonIp("203.0.113.5");
        BanList.uuidToRealIp.clear();
        OpList.load();
        for (String n : List.copyOf(OpList.ops.keySet())) OpList.remove(n);
        AdmitList.pending.clear();
        g = new FakeGame();
        FakeGame.P host = g.add("Host", 0, 0, 0);
        g.host = host.id;
        cmd = new ModerationCommands(g, new AdmitFlow(g, g));
        replies.clear();
    }

    private String last() {
        return replies.get(replies.size() - 1);
    }

    @Test
    void 방을_열지_않았으면_거절() {
        g.hosting = false;
        assertEquals(0, cmd.ban(out, "Alice", null));
        assertEquals(0, cmd.kick(out, "Alice", null));
        assertEquals(0, cmd.op(out, "Alice"));
        assertEquals(0, cmd.admit(out, "Alice", 0));
        assertEquals(List.of("cmd.not_hosting", "cmd.not_hosting", "cmd.not_hosting", "cmd.not_hosting"), replies);
    }

    @Test
    void 밴은_접속_중이면_내보낸다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        assertEquals(1, cmd.ban(out, "Alice", "도배"));
        assertTrue(BanList.isPlayerBanned(a.id.toString()));
        assertEquals("도배", BanList.getBanReason(a.id.toString()));
        assertEquals(List.of("Alice:msg.disc_banned"), g.kicks);
        assertEquals("cmd.banned", last());
        assertEquals(0, cmd.ban(out, "Alice", null));
        assertEquals("cmd.ban_already", last());
    }

    @Test
    void 접속_중이_아닌_계정도_밴한다() {
        var p = g.account("Offline");
        assertEquals(1, cmd.ban(out, "Offline", null));
        assertTrue(BanList.isPlayerBanned(p.id().toString()));
        assertTrue(g.kicks.isEmpty());
    }

    @Test
    void 방장과_없는_이름은_밴하지_않는다() {
        assertEquals(0, cmd.ban(out, "Host", null));
        assertEquals("cmd.ban_owner", last());
        assertEquals(0, cmd.ban(out, "Nobody", null));
        assertEquals("cmd.player_not_found", last());
    }

    @Test
    void IP_밴은_실제_IP로_하고_같은_IP_접속자를_모두_내보낸다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0), b = g.add("Bob", 0, 0, 0), c = g.add("Carol", 0, 0, 0);
        BanList.uuidToRealIp.put(a.id, "203.0.113.5");
        BanList.uuidToRealIp.put(b.id, "203.0.113.5");
        BanList.uuidToRealIp.put(c.id, "198.51.100.7");
        BanList.uuidToRealIp.put(g.host, "203.0.113.5");
        assertEquals(1, cmd.banIp(out, "Alice", null));
        assertTrue(BanList.isIpBanned("203.0.113.5"));
        assertEquals(List.of("Alice:msg.disc_ip_banned", "Bob:msg.disc_ip_banned"), g.kicks, "방장과 다른 IP 는 남는다");
        assertEquals("cmd.ip_banned_player", last());
        assertEquals(0, cmd.banIp(out, "203.0.113.5", null));
        assertEquals("cmd.ip_ban_already", last());
    }

    @Test
    void 실제_IP를_모르면_IP_밴을_거절() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        assertEquals(0, cmd.banIp(out, "Alice", null));
        assertEquals("cmd.ip_unresolved", last());
        BanList.uuidToRealIp.put(a.id, "127.0.0.1");
        assertEquals(0, cmd.banIp(out, "Alice", null));
        assertEquals("cmd.ip_unresolved", last());
    }

    @Test
    void 해제() {
        g.account("Offline");
        assertEquals(0, cmd.pardon(out, "Offline"));
        assertEquals("cmd.pardon_none", last());
        cmd.ban(out, "Offline", null);
        assertEquals(1, cmd.pardon(out, "offline"));
        assertEquals("cmd.unbanned", last());
        assertEquals(0, cmd.pardonAddress(out, "203.0.113.5"));
        assertEquals("cmd.pardon_ip_none", last());
        cmd.banIp(out, "203.0.113.5", null);
        assertEquals(1, cmd.pardonAddress(out, BanList.ipTag("203.0.113.5")), "표식으로도 해제한다");
        assertFalse(BanList.isIpBanned("203.0.113.5"));
    }

    @Test
    void 강퇴는_이유를_붙여_보낸다() {
        g.add("Alice", 0, 0, 0);
        assertEquals(1, cmd.kick(out, "Alice", null));
        assertEquals(List.of("Alice:§cKicked by an operator."), g.literalKicks);
        assertEquals(0, cmd.kick(out, "Host", null));
        assertEquals("cmd.kick_owner", last());
        assertEquals(0, cmd.kick(out, "Nobody", null));
        assertEquals("cmd.player_not_found", last());
    }

    @Test
    void OP는_레벨2로_올리고_파일에도_적는다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        assertEquals(1, cmd.op(out, "Alice"));
        assertEquals(List.of("+Alice:2"), g.grants);
        assertTrue(OpList.contains(a.id.toString()));
        assertEquals(0, cmd.op(out, "Alice"));
        assertEquals("cmd.op_already", last());
        assertEquals(1, cmd.deop(out, "Alice"));
        assertFalse(OpList.contains(a.id.toString()));
        assertEquals("-Alice", g.grants.get(g.grants.size() - 1));
        assertEquals(0, cmd.deop(out, "Alice"));
        assertEquals("cmd.deop_none", last());
    }

    @Test
    void 허용_명령() {
        g.add("Alice", 0, 0, 0);
        assertEquals(0, cmd.admit(out, "Alice", 0));
        assertEquals("cmd.admit_none", last());
        assertEquals(0, cmd.admit(out, "Alice", 2));
        assertEquals("cmd.unadmit_none", last());
    }

    @Test
    void 화이트리스트_추가_중복_삭제와_후보() {
        WhiteList.load();
        for (String n : List.copyOf(WhiteList.whitelist.values()).stream().map(o -> o.get("name").getAsString()).toList()) WhiteList.removePlayer(n);
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        assertEquals(0, cmd.whitelistList(out));
        assertEquals(1, cmd.whitelistAdd(out, "alice"));
        assertEquals("cmd.wl_added", last());
        assertFalse(cmd.whitelistCandidates().contains(a.name));
        assertEquals(0, cmd.whitelistAdd(out, "Alice"));
        assertEquals("cmd.wl_already", last());
        assertEquals(1, cmd.whitelistList(out));
        assertEquals(1, cmd.whitelistRemove(out, "ALICE"));
        assertEquals(0, cmd.whitelistRemove(out, "Alice"));
        assertEquals("cmd.wl_not", last());
        assertEquals(0, cmd.whitelistAdd(out, "Nobody"));
        assertEquals("cmd.player_not_found", last());
    }

    @Test
    void 자동완성_후보는_방장과_이미_그_상태인_사람을_뺀다() {
        FakeGame.P a = g.add("Alice", 0, 0, 0);
        g.add("Bob", 0, 0, 0);
        g.ops.add(a.id);
        assertEquals(List.of("Bob"), cmd.opCandidates());
        assertEquals(List.of("Alice", "Bob"), cmd.banCandidates());
        assertEquals(3, cmd.onlineNames().size());
    }
}
