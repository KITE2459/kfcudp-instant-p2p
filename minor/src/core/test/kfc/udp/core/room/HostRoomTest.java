package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HostRoomTest {

    @BeforeEach
    void 준비() {
        TestEnv.install();
        HostRoom.activeInviteCode = null;
        HostRoom.resetOptions();
        GuestRoom.reset();
    }

    @AfterEach
    void 정리() {
        준비();
    }

    @Test
    void 초대_코드는_10자이고_헷갈리는_글자가_없다() {
        for (int i = 0; i < 200; i++) assertTrue(HostRoom.generateCode().matches("[A-HJ-NP-Z2-9]{10}"));
    }

    @Test
    void 방이_없으면_방_정보도_없다() {
        assertEquals("", HostRoom.infoJson("creative", true));
    }

    @Test
    void 제목은_공개_방일_때만_싣는다() {
        HostRoom.activeInviteCode = "ABCD";
        HostRoom.activeTitle = "내 방";
        assertTrue(HostRoom.infoJson("creative", true).contains("\"title\":\"\""));
        HostRoom.activePublicRoom = true;
        String json = HostRoom.infoJson("creative", false);
        assertTrue(json.contains("\"title\":\"내 방\""));
        assertTrue(json.contains("\"mode\":\"creative\""));
        assertTrue(json.contains("\"signed\":false"));
    }

    @Test
    void 빈_제목의_공개_방은_방장_이름을_쓴다() {
        assertEquals("Room - Kite", HostRoom.titleOrDefault(true, "", "Kite"));
        assertEquals("", HostRoom.titleOrDefault(false, "", "Kite"));
        assertEquals("t", HostRoom.titleOrDefault(true, "t", "Kite"));
    }

    @Test
    void 비공개_방은_설정이_바뀌어도_다시_공지하지_않는다() {
        HostRoom.activeTitle = "a";
        assertFalse(HostRoom.announceChanged(false, "b", 10, "c", true, 8));
        assertTrue(HostRoom.announceChanged(true, "a", 8, "", false, 8), "공개로 바꾸면 공지");
        HostRoom.activePublicRoom = true;
        assertFalse(HostRoom.announceChanged(true, "a", 8, "", false, 8));
        assertTrue(HostRoom.announceChanged(true, "b", 8, "", false, 8));
        assertTrue(HostRoom.announceChanged(true, "a", 9, "", false, 8));
        assertTrue(HostRoom.announceChanged(true, "a", 8, "c", false, 8));
        assertTrue(HostRoom.announceChanged(true, "a", 8, "", true, 8));
        assertTrue(HostRoom.announceChanged(false, "a", 8, "", false, 8), "비공개로 내리기");
    }

    @Test
    void 접속자는_방장이_보낸_값을_방장은_자기_설정을_본다() {
        GuestRoom.applyGuestRoomState(5, null, true, null);
        assertTrue(GuestRoom.isBroadcastAllowedHere());
        assertEquals("", GuestRoom.roomStreamerChannelHere());
        GuestRoom.reset();
        assertEquals(0, GuestRoom.guestRoomMaxPlayers);
        assertFalse(GuestRoom.isBroadcastAllowedHere());
    }

    @Test
    void 상태와_알림은_번역_키로() {
        assertEquals("instant-p2p.msg.signaling_recovered", HostNotices.signalingKey(true, null, null));
        assertEquals("instant-p2p.msg.host_restricted", HostNotices.signalingKey(false, "403", null));
        assertEquals("instant-p2p.msg.signaling_unreachable", HostNotices.signalingKey(false, null, null));
        assertEquals("instant-p2p.msg.host_outdated", HostNotices.startFailureKey(new java.io.IOException("handshake failed: HTTP/1.1 426"), null));
        assertEquals("instant-p2p.msg.host_failed", HostNotices.startFailureKey(new IllegalStateException(), null));
        var unauthorized = new java.io.IOException("handshake failed: HTTP/1.1 401 Unauthorized");
        assertEquals("instant-p2p.msg.host_need_premium", HostNotices.startFailureKey(unauthorized, null));
        assertEquals("instant-p2p.msg.host_relogin", HostNotices.startFailureKey(unauthorized, "relogin"));
        assertEquals("instant-p2p.msg.host_server_error", HostNotices.startFailureKey(new java.io.IOException("handshake failed: HTTP/1.1 502 Bad Gateway"), null));
        assertEquals("instant-p2p.msg.host_unreachable", HostNotices.startFailureKey(new java.net.ConnectException("refused"), "network"));
        assertEquals("instant-p2p.msg.host_mojang_down", HostNotices.signalingKey(false, "401", "mojang"));
        assertEquals("instant-p2p.msg.room_nolog", HostNotices.noticeKey("nolog"));
        assertNull(HostNotices.noticeKey("update"));
        assertNull(HostNotices.rejectText(false, "401"));
    }

    @Test
    void 인원은_서버가_센_전체_수에서_방장을_뺀_게스트_수로_둔다() {
        HostRoom.activePublicRoom = false;
        HostRoom.setPlayerCount(4); // 방장 + 게스트 3
        assertEquals(3, HostRoom.activeGuestCount);
        HostRoom.setPlayerCount(1); // 방장만
        assertEquals(0, HostRoom.activeGuestCount);
        HostRoom.setPlayerCount(0); // 세는 도중 방장도 목록에 없을 때 음수가 되지 않는다
        assertEquals(0, HostRoom.activeGuestCount);
    }
}
