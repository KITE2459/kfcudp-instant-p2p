package kfc.udp.client.mixin.routing;

//? if >=26.1 {
/*import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
*///?} else {
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.network.MultiplayerServerListPinger;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.1 {
/*@Mixin(ServerStatusPinger.class)
*///?} else {
@Mixin(MultiplayerServerListPinger.class)
//?}
public class ServerAddressMixin {

    //? if >=26.1 {
    /*@Inject(method = "pingServer", at = @At("HEAD"), cancellable = true)
    private void kfcudp$handleSpecialPing(
            ServerData entry, Runnable saver, Runnable pingCallback,
            net.minecraft.server.network.EventLoopGroupHolder backend, CallbackInfo ci) {
        if (entry == null || entry.ip == null) return;

        // 초대 코드는 비밀이다 — 호스트 이름처럼 DNS 로 조회하지 않는다(핑을 하지 않는다)
        if (entry.ip.startsWith("quic.")) ci.cancel();
    }
    *///?}
    //? if >=1.21.11 <26.1 {
    /*@Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void kfcudp$handleSpecialPing(
            ServerInfo entry, Runnable saver, Runnable pingCallback,
            net.minecraft.network.NetworkingBackend backend, CallbackInfo ci) {
        if (entry == null || entry.address == null) return;

        // 초대 코드는 비밀이다 — 호스트 이름처럼 DNS 로 조회하지 않는다(핑을 하지 않는다)
        if (entry.address.startsWith("quic.")) ci.cancel();
    }
    *///?}
    //? if <1.21.11 {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void kfcudp$handleSpecialPing(
            ServerInfo entry, Runnable saver, Runnable pingCallback, CallbackInfo ci) {
        if (entry == null || entry.address == null) return;

        // 초대 코드는 비밀이다 — 호스트 이름처럼 DNS 로 조회하지 않는다(핑을 하지 않는다)
        if (entry.address.startsWith("quic.")) ci.cancel();
    }
    //?}
}
