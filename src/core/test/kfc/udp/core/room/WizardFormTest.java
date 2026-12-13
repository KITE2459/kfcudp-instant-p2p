package kfc.udp.core.room;

import static org.junit.jupiter.api.Assertions.*;

import kfc.udp.core.TestEnv;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.room.WizardSteps.Step;
import kfc.udp.core.streamer.StreamerPicker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WizardFormTest {
    /** 키와 인자를 그대로 이어 붙이는 번역기. */
    private static final WizardForm.Tr TR = (key, args) -> args.length == 0 ? key : key + java.util.Arrays.toString(args);

    @BeforeEach
    void 준비() {
        TestEnv.install();
    }

    @Test
    void 정원은_범위_안의_정수만_받는다() {
        WizardForm f = new WizardForm();
        f.maxText = "12";
        assertTrue(f.validateMax(TR));
        assertEquals(12, f.maxPlayers);
        assertEquals("", f.maxError);
        f.maxText = "1";
        assertFalse(f.validateMax(TR));
        assertEquals(12, f.maxPlayers); // 틀린 입력은 값을 바꾸지 않는다
        assertTrue(f.maxError.contains("instant-p2p.wizard.game.err.max"));
        f.maxText = "abc";
        assertFalse(f.validateMax(TR));
    }

    @Test
    void 정원_버튼은_범위에서_멈춘다() {
        WizardForm f = new WizardForm();
        f.maxPlayers = HostRoom.MAX_PLAYERS;
        assertEquals(HostRoom.MAX_PLAYERS, f.steppedMax(1));
        f.maxPlayers = HostRoom.MIN_PLAYERS;
        assertEquals(HostRoom.MIN_PLAYERS, f.steppedMax(-1));
        f.maxPlayers = 8;
        assertEquals(9, f.steppedMax(1));
    }

    @Test
    void 옵션_켜고_끄기() {
        WizardForm f = new WizardForm();
        f.allowCheats = false;
        assertFalse(f.toggleOption(0));
        assertTrue(f.option(0));
        f.toggleOption(0);
        assertFalse(f.option(0));
        boolean before = f.discordOnly;
        f.toggleOption(4);
        assertEquals(!before, f.discordOnly);
    }

    @Test
    void 방송을_끄는_건_경고_없이_된다() {
        WizardForm f = new WizardForm();
        f.allowBroadcast = true;
        assertFalse(f.toggleOption(2));
        assertFalse(f.allowBroadcast);
    }

    @Test
    void 스트리머는_중복과_개수_제한을_받는다() {
        WizardForm f = new WizardForm();
        StreamerPicker.Row a = new StreamerPicker.Row("가나다", "id1", 1, true);
        assertTrue(f.addStreamer(a, TR));
        assertEquals("", f.streamerError);
        assertFalse(f.addStreamer(a, TR));
        assertEquals("instant-p2p.wizard.streamers.err.dup", f.streamerError);
        assertFalse(f.addStreamer(null, TR));
        for (int i = 1; f.streamers.size() < P2PConfig.MAX_STREAMER_CHANNELS; i++) {
            assertTrue(f.addStreamer(new StreamerPicker.Row("방송인" + i, "x" + i, 1, true), TR));
        }
        assertFalse(f.addStreamer(new StreamerPicker.Row("하나더", "z", 1, true), TR));
        assertTrue(f.streamerError.contains("instant-p2p.wizard.streamers.err.full"));
        f.removeChip(true, 0);
        assertEquals("", f.streamerError);
        assertEquals(P2PConfig.MAX_STREAMER_CHANNELS - 1, f.streamers.size());
    }

    @Test
    void 태그를_더하고_뺀다() {
        WizardForm f = new WizardForm();
        f.tags.clear();
        f.addTags("야생,건축", TR);
        assertEquals("", f.tagError);
        assertTrue(f.hasTag("야생"));
        f.removeChip(false, 0);
        assertFalse(f.hasTag("야생"));
        assertEquals("", f.tagError);
    }

    @Test
    void 초대방_요약은_제목과_태그를_안_쓴다() {
        WizardForm f = new WizardForm();
        f.publicRoom = false;
        var rows = f.summary(TR, i -> "모험");
        assertEquals("instant-p2p.wizard.confirm.no_title", rows.get(1).value());
        assertEquals("instant-p2p.wizard.confirm.no_tags", rows.get(2).value());
        assertEquals(Step.ROOM, rows.get(2).target()); // 태그 단계는 건너뛰었으니 방 단계로 돌아간다
        assertNull(f.titleOrNull());
    }

    @Test
    void 공개방_요약은_제목_없으면_기본_제목() {
        WizardForm f = new WizardForm();
        f.publicRoom = true;
        f.defaultTitle = "내 방";
        f.title = "  ";
        f.tags.clear();
        var rows = f.summary(TR, i -> "모험");
        assertEquals("내 방", rows.get(1).value());
        assertEquals("instant-p2p.wizard.confirm.none", rows.get(2).value());
        assertEquals(Step.TAGS, rows.get(2).target());
        f.title = "  새 제목 ";
        assertEquals("새 제목", f.titleOrNull());
    }

    @Test
    void 방을_열_때_고른_값이_다음_마법사의_처음_값이_된다() {
        WizardForm f = new WizardForm();
        f.publicRoom = true;
        f.title = " 우리 방 ";
        f.maxPlayers = 20;
        f.mode = 0;
        f.applyToConfig();
        WizardForm next = new WizardForm();
        assertTrue(next.publicRoom);
        assertEquals("우리 방", next.title);
        assertEquals("20", next.maxText);
        assertEquals(0, next.mode);
        next.publicRoom = false;
        next.title = "";
        next.applyToConfig();
        assertEquals("우리 방", new WizardForm().title); // 초대 코드 방을 열어도 공개 방 제목은 남는다
        P2PConfig.setLastRoom(new P2PConfig.LastRoom(false, "", 8, "adventure", false));
    }
}
