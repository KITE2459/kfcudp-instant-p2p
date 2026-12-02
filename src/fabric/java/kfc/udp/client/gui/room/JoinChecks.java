package kfc.udp.client.gui.room;

import kfc.udp.client.gui.safety.SafetyWarningScreen;
import kfc.udp.core.room.PublicRoomBrowser;
//? if >=26.1 {
/*import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.gui.screen.Screen;
//?}

import java.util.Objects;
import java.util.function.Consumer;

/**
 * 방 목록에서 방에 들어가기 전의 확인 순서 — 디스코드 인증자 전용 방 → 정원이 찬 방(특권) → 방송 비허용 방 → 접속.
 * 화면(RoomListScreen)은 {@link #start} 하나만 부르고, 마지막에 {@code join} 이 초대 코드로 접속한다.
 */
final class JoinChecks {
    private JoinChecks() {
    }

    /** "디스코드 인증자만" 방인데 내가 미인증으로 확인돼 있으면 접속하지 않고 연동 화면을 이유와 함께 연다. 상태를 모르면(아직 못 받았거나
     * 조회 실패) 그냥 진행한다 — 실제로 막는 건 서버(discord-required)이고, 여기는 접속 화면을 거쳐 거절당하는 수고를 줄이는 안내일 뿐이다. */
    static void start(Screen parent, PublicRoomBrowser.RoomEntry r, Consumer<String> join) {
        kfc.udp.core.streamer.DiscordLink.Status s = kfc.udp.core.streamer.DiscordLink.cached();
        // 방송인 권한이 있으면 연동 없이 들어간다 — 서버(rendezvous.go isStreamer)도 같은 규칙으로 통과시킨다. 권한은 서명된 역할 응답(Roles)에서 온 값이다.
        boolean streamer = false;
        try {
            String me = kfc.udp.core.signaling.MojangAuth.currentUuidOrNull();
            streamer = me != null && kfc.udp.core.room.Roles.isStreamer(java.util.UUID.fromString(me));
        } catch (IllegalArgumentException ignored) {
            // UUID 모양이 아니면 방송인으로 보지 않는다
        }
        if (r.discordOnly() && s != null && !s.verified() && !streamer) {
            //? if >=26.1 {
            /*Objects.requireNonNull(net.minecraft.client.Minecraft.getInstance()).setScreenAndShow(new DiscordLinkScreen(parent, true));
            *///?} else {
            Objects.requireNonNull(net.minecraft.client.MinecraftClient.getInstance()).setScreen(new DiscordLinkScreen(parent, true));
            //?}
            return;
        }
        confirmCapacity(parent, r, join);
    }

    /** 정원이 찬 방에 개발자·서포터 특권으로 밀고 들어가려 할 때 — "다시 보지 않기"를 안 눌렀다면
     * — 접속 전에 한 번 확인한다. 개발자·서포터도 이제 정원에 그대로 세이므로(P2PBanManager.
     * countedPlayers), 특권은 "정원이 차도 들어갈 수 있다"는 뜻이 됐다 — 조용히 들어가는 대신
     * 한 번은 스스로 확인하게 한다. 방 목록에 이미 있는 현재/최대 인원(r)만으로 판단하므로
     * (RoomMembersProbe 같은 별도 네트워크 조회 없이) 초대 코드로 직접 입장할 때는 이 확인이
     * 안 뜬다 — 그 경로는 사전에 정원을 알 방법이 없다. */
    private static void confirmCapacity(Screen parent, PublicRoomBrowser.RoomEntry r, Consumer<String> join) {
        //? if >=26.1 {
        /*java.util.UUID me = net.minecraft.client.Minecraft.getInstance().getUser().getProfileId();
        *///?} else {
        java.util.UUID me = net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
        //?}
        boolean full = r.maxPlayers() > 0 && r.currentPlayers() >= r.maxPlayers();
        if (!full || me == null || !kfc.udp.core.room.Ranks.hasPerk(me)
                || kfc.udp.core.config.P2PConfig.isCapacityBypassWarningDismissed()) {
            confirmBroadcast(parent, r, join);
            return;
        }
        //? if >=26.1 {
        /*net.minecraft.client.Minecraft.getInstance().setScreenAndShow(new SafetyWarningScreen(parent,
                "instant-p2p.join_capacity_warning.heading", "instant-p2p.join_capacity_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.core.config.P2PConfig::setCapacityBypassWarningDismissed,
                () -> confirmBroadcast(parent, r, join)));
        *///?} else {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(new SafetyWarningScreen(parent,
                "instant-p2p.join_capacity_warning.heading", "instant-p2p.join_capacity_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.core.config.P2PConfig::setCapacityBypassWarningDismissed,
                () -> confirmBroadcast(parent, r, join)));
        //?}
    }

    /** 방송 비허용 방(P2PConfig.isBroadcastTagged가 false)이면 — "다시 보지 않기"를 안 눌렀다면
     * — 접속 전에 노란 확인 팝업을 한 번 띄운다. 방송 중인 사람이 실수로 그런 방에 들어가는 걸
     * 막고, 방송 필터로 걸러 쓰라고 안내하기 위함(SafetyWarningScreen 클래스 주석 참고). */
    private static void confirmBroadcast(Screen parent, PublicRoomBrowser.RoomEntry r, Consumer<String> join) {
        if (kfc.udp.core.config.P2PConfig.isBroadcastTagged(r.channel())
                || kfc.udp.core.config.P2PConfig.isBroadcastJoinWarningDismissed()) {
            join.accept(r.code());
            return;
        }
        String code = r.code();
        //? if >=26.1 {
        /*net.minecraft.client.Minecraft.getInstance().setScreenAndShow(new SafetyWarningScreen(parent,
                "instant-p2p.join_broadcast_warning.heading", "instant-p2p.join_broadcast_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.core.config.P2PConfig::setBroadcastJoinWarningDismissed,
                () -> join.accept(code)));
        *///?} else {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(new SafetyWarningScreen(parent,
                "instant-p2p.join_broadcast_warning.heading", "instant-p2p.join_broadcast_warning.message",
                0xFFFFFF55, 0xFF1A1A00, kfc.udp.core.config.P2PConfig::setBroadcastJoinWarningDismissed,
                () -> join.accept(code)));
        //?}
    }
}
