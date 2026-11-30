// NeoForge 시작 코드 — 클라이언트는 기존 KfcudpClient(Fabric 의 ClientModInitializer 모양)를, 전용 서버는 KfcudpServer 를 그대로 부른다. @Mod 진입점은 kfc.udp.nfmerged.NeoEntry 가 한다.
// 클라이언트·서버 클래스는 이 소스 세트에서 보이지 않거나 환경마다 달라 이름으로 불러 온다. 통합 jar 에서는 클래스 이름이 묶음별로 옮겨지므로 접두사(pkg)를 받는다.
package kfc.udp.neoforge;

import net.fabricmc.api.ClientModInitializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

public final class KfcudpNeoForge {
    /** @param pkg 클래스 이름 접두사 — "kfc.udp."(개발 빌드) 또는 "kfc.udp.nN."(통합 jar 의 묶음) */
    public KfcudpNeoForge(IEventBus modBus, String pkg) {
        Bridge.install(modBus);
        if (FMLEnvironment.getDist().isClient()) {
            ClientBridge.install();
            try {
                ((ClientModInitializer) Class.forName(pkg + "client.KfcudpClient").getDeclaredConstructor().newInstance()).onInitializeClient();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("instant-p2p 클라이언트를 시작하지 못했다", e);
            }
        } else {
            try {
                ((net.fabricmc.api.DedicatedServerModInitializer) Class.forName(pkg + "server.KfcudpServer").getDeclaredConstructor().newInstance()).onInitializeServer();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("instant-p2p 서버를 시작하지 못했다", e);
            }
        }
    }
}
