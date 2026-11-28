package kfc.udp.client.mixin.chat;

import kfc.udp.client.chatguard.ChatGuard;
import kfc.udp.client.hostlog.HostEventLog;
import kfc.udp.client.moderation.P2PBanManager;
//? if >=26.1 {
/*import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
*///?} else {
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 채팅 도배 방어(ChatGuard) 연결 지점. 두 군데다:
 * 패킷이 도착한 곳(HEAD)에서 시도를 세어 1초에 10번 이상이면 내보내고, 서명 확인이 끝나 다른 사람에게 전달하기 직전에서 공개 방의 1초 제한을 건다.
 * 전달 직전에서 막는 이유는 서명 채팅의 이어짐(앞 메시지 서명)이 이미 처리된 뒤라 막아도 연결이 끊기지 않기 때문이다.
 * 같은 자리에서 그 줄을 방장 기록(HostEventLog)에 남긴다 — 막힌 줄도 "막힘" 표시와 함께 남긴다(AI 검토·신고 맥락).
 */
//? if >=26.1 {
/*@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ChatGuardMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleChat", at = @At("HEAD"), cancellable = true)
    private void kfcudp$chatPacket(ServerboundChatPacket packet, CallbackInfo ci) {
        if (ChatGuard.onPacket(this.player)) ci.cancel();
    }

    @Inject(method = "broadcastChatMessage", at = @At("HEAD"), cancellable = true)
    private void kfcudp$chatDeliver(PlayerChatMessage message, CallbackInfo ci) {
        boolean ok = ChatGuard.allowChat(this.player, message.signedContent(), message);
        HostEventLog.chat(P2PBanManager.profileId(this.player.getGameProfile()).toString(),
                P2PBanManager.profileName(this.player.getGameProfile()), message.signedContent(), !ok);
        if (!ok) ci.cancel();
    }
}
*///?} else {
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ChatGuardMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "onChatMessage", at = @At("HEAD"), cancellable = true)
    private void kfcudp$chatPacket(ChatMessageC2SPacket packet, CallbackInfo ci) {
        if (ChatGuard.onPacket(this.player)) ci.cancel();
    }

    @Inject(method = "handleDecoratedMessage", at = @At("HEAD"), cancellable = true)
    private void kfcudp$chatDeliver(SignedMessage message, CallbackInfo ci) {
        boolean ok = ChatGuard.allowChat(this.player, message.getSignedContent(), message);
        HostEventLog.chat(P2PBanManager.profileId(this.player.getGameProfile()).toString(),
                P2PBanManager.profileName(this.player.getGameProfile()), message.getSignedContent(), !ok);
        if (!ok) ci.cancel();
    }
}
//?}
