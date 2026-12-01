package kfc.udp.client.mixin.routing;

import kfc.udp.client.KfcudpClient;
import kfc.udp.core.quic.QuicBridge;
//? if >=26.1 {
/*import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
*///?} else {
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.packet.s2c.common.ServerTransferS2CPacket;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 방장이 접속자를 <b>다른 서버로 보내는(transfer) 패킷을 막는다</b>. 바닐라는 이 패킷을 받으면 확인 없이 연결을 끊고 패킷에 적힌 주소로 바로 접속한다 —
 * 악의적인 방장이 이걸로 접속자를 자기 서버로 끌고 가면 접속자의 <b>진짜 IP</b>가 드러난다(중계 통신을 쓰던 사람도 마찬가지).
 * 이 모드의 방에 접속자로 들어가 있는 동안에만 막는다(다른 서버·싱글플레이는 바닐라 그대로).
 */
@Mixin(
        //? if >=26.1 {
        /*ClientCommonPacketListenerImpl.class
        *///?} else {
        ClientCommonNetworkHandler.class
        //?}
)
public abstract class TransferBlockMixin {

    //? if >=26.1 {
    /*@Inject(method = "handleTransfer", at = @At("HEAD"), cancellable = true)
    private void kfcudp$blockTransfer(ClientboundTransferPacket packet, CallbackInfo ci) {
    *///?} else {
    @Inject(method = "onServerTransfer", at = @At("HEAD"), cancellable = true)
    private void kfcudp$blockTransfer(ServerTransferS2CPacket packet, CallbackInfo ci) {
    //?}
        if (QuicBridge.getActiveConnectionUsesRelay() == null) return; // 이 모드의 방에 접속한 동안만
        ci.cancel();
        kfc.udp.client.room.HostCallbacks.onTransferBlocked();
    }
}
