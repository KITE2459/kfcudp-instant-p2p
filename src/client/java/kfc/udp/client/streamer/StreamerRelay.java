package kfc.udp.client.streamer;

import kfc.udp.client.room.Roles;
import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.util.P2PConfig;

//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
//?}

import java.util.UUID;

/**
 * 방송인(streamer) 권한이 있는 계정은 중계 통신 강제를 <b>한 번만</b> 자동으로 켠다 — 방송 화면에 시청자·상대의 IP 가 비치지 않게 하는 보호다.
 * 한 번만이라 사용자가 나중에 꺼도 다시 켜지 않는다(P2PConfig.streamerRelayDone). 실제로 꺼져 있던 것이 켜질 때만 마인크래프트 알림(토스트)으로 알린다.
 * 확인 시점: 게임을 켤 때(KfcudpClient.onInitializeClient)와 치지직 연동이 확인됐을 때(ChzzkLinkScreen) — 두 번 다 역할 목록을 서버에서 새로 받은 뒤 본다.
 */
public final class StreamerRelay {

    private StreamerRelay() {}

    /** 역할 목록을 새로 받아 온 뒤(백그라운드) 클라이언트 스레드에서 {@link #checkNow()} 를 한다. */
    public static void refreshAndCheck() {
        if (P2PConfig.isStreamerRelayDone()) return; // 이미 한 번 했으면 네트워크도 타지 않는다
        Roles.refreshThen(() -> runOnClient(StreamerRelay::checkNow));
    }

    private static void checkNow() {
        if (P2PConfig.isStreamerRelayDone()) return;
        String me = MojangAuth.currentUuidOrNull();
        if (me == null || !Roles.isStreamer(UUID.fromString(me))) return;
        P2PConfig.setStreamerRelayDone(true); // 방송인으로 확인된 이상 한 번 처리한 것으로 친다(이미 켜져 있었어도)
        if (P2PConfig.isRelayOnly()) return;  // 이미 켜져 있으면 알릴 변화가 없다
        P2PConfig.setRelayOnly(true);
        toast("instant-p2p.toast.streamer_relay.title", "instant-p2p.toast.streamer_relay.body");
    }

    private static void runOnClient(Runnable r) {
        //? if >=26.1 {
        /*Minecraft.getInstance().execute(r);
        *///?} else {
        MinecraftClient.getInstance().execute(r);
        //?}
    }

    /** 마인크래프트 알림(토스트) 한 줄 — 번역 키 두 개(제목·본문). 클라이언트 스레드에서 부른다. */
    public static void toast(String titleKey, String bodyKey, Object... bodyArgs) {
        //? if >=26.2 {
        /*Minecraft mc = Minecraft.getInstance();
        SystemToast.add(mc.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable(titleKey), Component.translatable(bodyKey, bodyArgs));
        *///?}
        //? if >=26.1 <26.2 {
        /*Minecraft mc = Minecraft.getInstance();
        SystemToast.add(mc.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable(titleKey), Component.translatable(bodyKey, bodyArgs));
        *///?}
        //? if <26.1 {
        MinecraftClient mc = MinecraftClient.getInstance();
        SystemToast.add(mc.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
                Text.translatable(titleKey), Text.translatable(bodyKey, bodyArgs));
        //?}
    }
}
