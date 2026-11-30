// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.client.command.v2;

/** 클라이언트 명령 소스 자리 채우기 — NeoForge 에서는 {@code ClientCommands.literal} 이 만든 명령을 NeoForge 의 클라이언트 명령 트리에 그대로 옮겨 단다(소스를 쓰지 않는 명령만 지원). */
public final class FabricClientCommandSource {
    private FabricClientCommandSource() {}
}
