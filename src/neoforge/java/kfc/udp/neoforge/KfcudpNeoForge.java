// NeoForge 진입점 — 클라이언트는 기존 KfcudpClient(Fabric 의 ClientModInitializer 모양)를 그대로 부른다.
// 클라이언트 클래스는 이 소스 세트에서 보이지 않으므로 이름으로 불러 온다(전용 서버에서는 아예 로드하지 않는다).
package kfc.udp.neoforge;

import net.fabricmc.api.ClientModInitializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod("instant_p2p")
public final class KfcudpNeoForge {
    public KfcudpNeoForge(IEventBus modBus) {
        Bridge.install(modBus);
        if (FMLEnvironment.getDist().isClient()) {
            ClientBridge.install();
            try {
                ((ClientModInitializer) Class.forName("kfc.udp.client.KfcudpClient").getDeclaredConstructor().newInstance()).onInitializeClient();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("instant-p2p 클라이언트를 시작하지 못했다", e);
            }
        }
    }
}
