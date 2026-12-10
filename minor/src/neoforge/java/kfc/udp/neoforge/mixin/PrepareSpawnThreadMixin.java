// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package kfc.udp.neoforge.mixin;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * 접속 설정 단계의 spawn 준비(PrepareSpawnTask.start, 마크 1.21.9 부터)는 Netty 스레드에서 불리는데, 그 안에서 청크 티켓·거리 갱신(DistanceManager)을 건드린다 —
 * 서버 스레드가 같은 시각에 틱하면 fastutil 집합이 깨져 서버가 죽는다(ArrayIndexOutOfBounds·NoSuchElement·NPE, 스택에 우리 코드는 없다). 터널 접속(QUIC 이 돌아 타이밍이 달라질 때)에서
 * 드물게 재현됐다. 시작을 서버 스레드로 옮겨 경쟁을 없앤다 — tick() 은 state 가 비어 있는 동안 false 를 돌려주므로 start 가 조금 늦어도 안전하다.
 * 대상 클래스가 없는 마크 버전(1.21.8 이하)에서는 @Pseudo 라서 그냥 건너뛴다.
 */
@Pseudo
@Mixin(targets = "net.minecraft.server.network.config.PrepareSpawnTask")
public abstract class PrepareSpawnThreadMixin {
    @Shadow @Final MinecraftServer server;

    @Shadow public abstract void start(Consumer<Packet<?>> out);

    @Inject(method = "start", at = @At("HEAD"), cancellable = true)
    private void kfcudp$onServerThread(Consumer<Packet<?>> out, CallbackInfo ci) {
        if (server.isSameThread()) return;
        server.execute(() -> start(out));
        ci.cancel();
    }
}
