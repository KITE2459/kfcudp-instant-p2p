package kfc.udp.client.room;

import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.core.room.ClientTickRate;
import kfc.udp.server.ClientTickServer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
*///?} else {
import net.minecraft.client.MinecraftClient;
//?}

/**
 * 클라이언트 틱 따라가기의 접속자 쪽(방장 본인 포함) — 서버가 켜면 클라이언트 틱이 서버 틱을 따라간다(바닐라는 20에서 막는다, ClientTickMixin).
 * 1초마다 잰 실제 틱 수를 서버에 알린다. 서버에 들어올 때마다 바닐라로 초기화하고, 서버가 켜져 있으면 들어온 직후와 켜고 끌 때 알려 준다(주기 신호 없음)
 * (Velocity 로 다른 서버로 옮겨 가면 끊김 사건 없이 소식만 끊긴다). 서버 쪽은 server.ClientTickServer.
 */
public final class ClientTickSync {
    private ClientTickSync() {}

    private static boolean follow;
    private static boolean lastOn;
    private static int ticks, lastSent;
    private static long since;

    private static boolean following() {
        return follow;
    }

    /** ClientTickMixin 이 프레임마다 부른다. */
    public static float targetMillis(float vanillaMillis, float serverMillis) {
        boolean on = following();
        if (on != lastOn) {
            lastOn = on;
            kfc.udp.client.KfcudpClient.LOG.info("[clienttick] 따라가기 {}", on ? "켜짐" : "꺼짐");
        }
        return ClientTickRate.targetMillis(vanillaMillis, serverMillis, on);
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ClientTickServer.State.ID, (payload, context) -> receive(payload.follow()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> follow = false);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> follow = false); // 서버에 들어올 때마다(프록시로 서버를 옮길 때도) 20 에서 다시 시작 — 새 서버가 켜져 있으면 1초 안에 알려 준다
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ticks++;
            long now = System.currentTimeMillis();
            if (now - since < 1000) return;
            int value = ClientTickRate.measured(ticks, now - since);
            ticks = 0;
            since = now;
            if (!following() || value == lastSent) return;
            lastSent = value;
            try {
                ClientPlayNetworking.send(new ClientTickServer.Report(value));
            } catch (RuntimeException ignored) { // NeoForge 는 상대가 모르는 채널로 보내면 던질 수 있다 — 점수만 20 으로 남는다
            }
        });
    }

    private static void receive(boolean on) {
        boolean was = following();
        follow = on;
        if (was == on) return;
        lastSent = 0;
        ticks = 0;
        since = System.currentTimeMillis();
        if (on) tellClient(P2PBanManager.msgFb("instant-p2p.msg.clienttick_on",
                "The host turned on client tick follow."));
    }

    //? if >=26.1 {
    /*private static void tellClient(net.minecraft.network.chat.Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(text);
    }
    *///?} else {
    private static void tellClient(net.minecraft.text.Text text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.sendMessage(text, false);
    }
    //?}
}
