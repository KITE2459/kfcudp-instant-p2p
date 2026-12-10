package kfc.udp.client.mixin.ui;

import kfc.udp.client.room.ClientTickSync;
//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 바닐라는 클라이언트 틱 간격을 max(50ms, 서버 간격)으로 잡는다 — 방장이 켠 방에서만 50ms 아래를 허용한다(ClientTickSync). */
//? if >=26.1 {
/*@Mixin(Minecraft.class)
*///?} else {
@Mixin(MinecraftClient.class)
//?}
public abstract class ClientTickMixin {

    //? if >=26.1 {
    /*@Shadow
    public ClientLevel level;

    @Inject(method = "getTickTargetMillis", at = @At("RETURN"), cancellable = true)
    private void kfcudp$followServerTick(float millis, CallbackInfoReturnable<Float> cir) {
        if (level != null && level.tickRateManager().runsNormally()) {
            cir.setReturnValue(ClientTickSync.targetMillis(cir.getReturnValueF(), level.tickRateManager().millisecondsPerTick()));
        }
    }
    *///?} else {
    @Shadow
    public ClientWorld world;

    @Inject(method = "getTargetMillisPerTick", at = @At("RETURN"), cancellable = true)
    private void kfcudp$followServerTick(float millis, CallbackInfoReturnable<Float> cir) {
        if (world != null && world.getTickManager().shouldTick()) {
            cir.setReturnValue(ClientTickSync.targetMillis(cir.getReturnValueF(), world.getTickManager().getMillisPerTick()));
        }
    }
    //?}
}
