// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.message.v1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;

public final class ServerMessageEvents {
    public static final Event<ChatMessage> CHAT_MESSAGE = new Event<>();

    private ServerMessageEvents() {}

    public interface ChatMessage { void onChatMessage(PlayerChatMessage message, ServerPlayer sender, ChatType.Bound params); }
}
