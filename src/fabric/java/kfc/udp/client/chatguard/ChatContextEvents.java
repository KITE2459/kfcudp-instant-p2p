package kfc.udp.client.chatguard;

import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.core.chat.ChatContext;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/** 최근 채팅(core 의 {@link ChatContext})에 게임 이벤트를 이어 준다 — 채팅·게임 메시지 수신, 30초마다 저장. */
public final class ChatContextEvents {

    private static int cooldown;

    private ChatContextEvents() {}

    public static void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                ChatContext.add(sender == null ? "" : P2PBanManager.profileName(sender), message.getString(),
                        sender == null ? null : P2PBanManager.profileId(sender).toString(), ChatProof.capture(signedMessage, sender)));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) ChatContext.add("", message.getString(), null, null); // 액션바(overlay)는 채팅이 아니다
        });
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (--cooldown <= 0) {
                cooldown = ChatContext.SAVE_EVERY_TICKS;
                ChatContext.saveNow();
            }
        });
        Runtime.getRuntime().addShutdownHook(new Thread(ChatContext::saveNow, "instant-p2p-chat-save"));
    }
}
