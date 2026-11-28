package kfc.udp.merged;

import net.fabricmc.api.DedicatedServerModInitializer;

/** 통합 jar 의 전용 서버 진입점 — 이 마크 버전의 묶음에 든 KfcudpServer 로 넘긴다(Variants 주석). 클라이언트의 Entry 와 같은 방식이다. */
public final class ServerEntry implements DedicatedServerModInitializer {
    @Override public void onInitializeServer() {
        try {
            ((DedicatedServerModInitializer) Class.forName("kfc.udp." + Variants.group() + ".server.KfcudpServer")
                    .getDeclaredConstructor().newInstance()).onInitializeServer();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("instant-p2p 서버 초기화 실패", e);
        }
    }
}
