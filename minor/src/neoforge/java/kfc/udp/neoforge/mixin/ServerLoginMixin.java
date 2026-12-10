// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package kfc.udp.neoforge.mixin;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;

import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric API 의 ServerLoginConnectionEvents.QUERY_START 자리 — 로그인 인사(Hello)를 받은 직후, 월드에 들어오기 전에 알린다(IP 밴 확인, 등급 새로고침).
 * waitFor 한 future 가 끝날 때까지는 tick 을 건너뛰어 접속 판정을 미룬다(서버 틱은 그대로).
 * NeoForge 의 PlayerNegotiationEvent 는 26.x 에서 어디서도 불리지 않아 쓸 수 없다.
 */
@Mixin(ServerLoginPacketListenerImpl.class)
public class ServerLoginMixin {
    @Unique private final List<Future<?>> kfcudp$waits = new CopyOnWriteArrayList<>();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void kfcudp$hold(CallbackInfo ci) {
        for (Future<?> f : kfcudp$waits) if (!f.isDone()) { ci.cancel(); return; }
    }

    @Inject(method = "handleHello", at = @At("TAIL"))
    private void kfcudp$loginStart(ServerboundHelloPacket packet, CallbackInfo ci) {
        var server = ServerLifecycleHooks.getCurrentServer();
        for (var l : ServerLoginConnectionEvents.QUERY_START.listeners) l.onLoginStart((ServerLoginPacketListenerImpl) (Object) this, server, null, kfcudp$waits::add);
    }
}
