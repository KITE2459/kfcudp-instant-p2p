// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.client.command.v2;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

/** 1.21.x 의 Fabric API 이름(26.x 는 ClientCommands). */
public final class ClientCommandManager {
    private ClientCommandManager() {}

    public static LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) { return LiteralArgumentBuilder.literal(name); }
}
