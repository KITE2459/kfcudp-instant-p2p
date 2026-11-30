// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.event.lifecycle.v1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.MinecraftServer;

public final class ServerLifecycleEvents {
    public static final Event<ServerStarted> SERVER_STARTED = new Event<>();
    public static final Event<ServerStopping> SERVER_STOPPING = new Event<>();

    private ServerLifecycleEvents() {}

    public interface ServerStarted { void onServerStarted(MinecraftServer server); }

    public interface ServerStopping { void onServerStopping(MinecraftServer server); }
}
