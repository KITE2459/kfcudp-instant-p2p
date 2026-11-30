// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package kfc.udp.neoforge.mixin;

import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric API 의 ServerMessageEvents.CHAT_MESSAGE 자리 — NeoForge 의 ServerChatEvent 에는 서명된 메시지·채팅 종류가 없어 같은 지점(플레이어 채팅 전달)에 건다. */
@Mixin(PlayerList.class)
public class ChatBroadcastMixin {
    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V", at = @At("HEAD"))
    private void kfcudp$chat(PlayerChatMessage message, ServerPlayer sender, ChatType.Bound params, CallbackInfo ci) {
        for (var l : ServerMessageEvents.CHAT_MESSAGE.listeners) l.onChatMessage(message, sender, params);
    }
}
