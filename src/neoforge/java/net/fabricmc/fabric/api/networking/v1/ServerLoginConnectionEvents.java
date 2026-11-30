// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.networking.v1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;

public final class ServerLoginConnectionEvents {
    public static final Event<QueryStart> QUERY_START = new Event<>();

    private ServerLoginConnectionEvents() {}

    /** sender·synchronizer 는 쓰지 않는 자리(null) — 로그인 맨 앞에서 접속을 막는 용도만 지원한다. */
    public interface QueryStart { void onLoginStart(ServerLoginPacketListenerImpl handler, MinecraftServer server, LoginPacketSender sender, ServerLoginNetworking.LoginSynchronizer synchronizer); }
}
