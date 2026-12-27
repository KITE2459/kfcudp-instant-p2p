package kfc.udp.core.moderation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BanListTest {

    private static final String U1 = "11111111-1111-1111-1111-111111111111";
    private static final String U2 = "22222222-2222-2222-2222-222222222222";

    @BeforeEach
    void 초기화() {
        TestEnv.install();
        BanList.load(); // 파일에서 읽는다 — 이전 시험이 남긴 밴은 지운다
        for (BanList.BannedEntry e : BanList.listBannedPlayers()) BanList.pardonPlayerByUuid(e.uuid());
        BanList.pardonIp("203.0.113.9");
        BanList.pardonIpPlayer("Alice");
    }

    /** 예전 버전이 남긴 IP 밴 파일 — 이제 모드는 이런 항목을 만들지 않는다. */
    static void legacyIpBan(String ip) {
        try {
            java.nio.file.Path f = java.nio.file.Path.of("config", "instant-p2p", "banned-ips.json");
            java.nio.file.Files.createDirectories(f.getParent());
            java.nio.file.Files.writeString(f, "[{\"ip\":\"" + ip + "\",\"reason\":\"r\"}]");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        BanList.load();
    }

    @Test
    void IP_밴은_계정만_적고_서버_acl_로_보낸다() {
        BanList.banIpPlayer(U1, "Alice", "x");
        BanList.load();
        assertTrue(BanList.isIpBannedPlayer(U1));
        assertTrue(BanList.bannedIpList().contains("Alice"));
        var acl = com.google.gson.JsonParser.parseString(BanList.aclJson()).getAsJsonObject();
        assertTrue(acl.getAsJsonArray("ipBanned").toString().contains(U1.replace("-", "")));
        assertTrue(acl.getAsJsonArray("banned").toString().contains(U1.replace("-", "")));
        assertTrue(BanList.pardonIpPlayer("alice"));
        assertFalse(BanList.isIpBannedPlayer(U1));
    }

    @Test
    void 밴과_해제() {
        assertFalse(BanList.isPlayerBanned(U1));
        BanList.banPlayer(U1, "Alice", "도배");
        assertTrue(BanList.isPlayerBanned(U1));
        assertEquals("도배", BanList.getBanReason(U1));
        assertTrue(BanList.bannedNames().contains("Alice"));
        BanList.pardonPlayerByUuid(U1);
        assertFalse(BanList.isPlayerBanned(U1));
    }

    @Test
    void 이름으로_해제() {
        BanList.banPlayer(U1, "Alice", "x");
        BanList.pardonPlayer("alice"); // 대소문자 무시
        assertFalse(BanList.isPlayerBanned(U1));
    }

    @Test
    void 파일에_저장되고_다시_읽힌다() {
        BanList.banPlayer(U2, "Bob", "사유");
        BanList.load();
        assertTrue(BanList.isPlayerBanned(U2));
        assertEquals("Bob", BanList.listBannedPlayers().get(0).name());
    }

    @Test
    void 방_목록_차단_해시는_방마다_다르다() {
        BanList.banPlayer(U1, "Alice", "x");
        String hashes = BanList.encodeBannedPlayerHashes("ROOM-A");
        assertTrue(BanList.isBannedIn(hashes, "ROOM-A", U1));
        assertFalse(BanList.isBannedIn(hashes, "ROOM-B", U1), "다른 방의 해시로는 못 알아본다");
        assertFalse(BanList.isBannedIn(hashes, "ROOM-A", U2));
        assertFalse(BanList.isBannedIn("", "ROOM-A", U1));
    }

    @Test
    void 예전_IP_밴은_계속_적용되고_표식으로_해제한다() {
        legacyIpBan("203.0.113.9");
        assertTrue(BanList.isIpBanned("203.0.113.9"));
        assertFalse(BanList.isIpBanned("203.0.113.10"));
        String tag = BanList.ipTag("203.0.113.9");
        assertEquals(8, tag.length());
        assertEquals("203.0.113.9", BanList.resolveBannedIp(tag));
        assertFalse(BanList.bannedIpList().contains("203.0.113.9"), "자동완성에 실제 IP 를 보이지 않는다");
        BanList.pardonIp("203.0.113.9");
        assertFalse(BanList.isIpBanned("203.0.113.9"));
    }

    @Test
    void 재입장_도배는_막는다() {
        UUID id = UUID.randomUUID();
        for (int i = 0; i < 6; i++) assertFalse(BanList.loginTooOften(id), "6번까지는 통과 " + i);
        assertTrue(BanList.loginTooOften(id), "60초에 6번을 넘으면 막는다");
        assertTrue(BanList.loginTooOften(id), "잠금 중에는 계속 막는다");
        assertFalse(BanList.loginTooOften(UUID.randomUUID()), "다른 계정은 영향이 없다");
    }

    @Test
    void 방_정원() {
        BanList.setRoomMaxPlayers(7);
        assertEquals(7, BanList.getRoomMaxPlayers());
        BanList.setRoomMaxPlayers(0);
    }
}
