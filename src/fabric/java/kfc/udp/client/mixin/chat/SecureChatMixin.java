package kfc.udp.client.mixin.chat;

import kfc.udp.client.KfcudpClient;
import net.minecraft.server.MinecraftServer;
//? if >=26.1 {
/*import net.minecraft.client.server.IntegratedServer;
*///?} else {
import net.minecraft.server.integrated.IntegratedServer;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 이 모드로 연 방은 채팅 서명을 <b>강제</b>한다 — 서명을 끄는 모드를 쓰는 접속자는 들어오지 못한다.
 * 바닐라 통합 서버는 이 값이 항상 false 라(전용 서버만 server.properties 로 켠다) 여기서 true 로 돌려준다.
 * 서명이 붙어야 신고 때 "이 줄을 그 사람이 썼다"를 방장 없이도 확인할 수 있고, 서버는 이 강제를 켠 방만 공개 방 목록에 올린다.
 */
@Mixin(MinecraftServer.class)
public abstract class SecureChatMixin {

    //? if >=26.1 {
    /*@Inject(method = "enforceSecureProfile", at = @At("HEAD"), cancellable = true)
    *///?} else {
    @Inject(method = "shouldEnforceSecureProfile", at = @At("HEAD"), cancellable = true)
    //?}
    private void kfcudp$enforceSigned(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof IntegratedServer && kfc.udp.core.room.HostRoom.isRoomActive()) cir.setReturnValue(true);
    }
}
