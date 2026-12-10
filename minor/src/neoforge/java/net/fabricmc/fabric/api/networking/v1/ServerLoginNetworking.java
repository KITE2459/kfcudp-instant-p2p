// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.networking.v1;

public final class ServerLoginNetworking {
    private ServerLoginNetworking() {}

    /** future 가 끝날 때까지 그 접속의 로그인을 미룬다 — 구현은 ServerLoginMixin. */
    public interface LoginSynchronizer { void waitFor(java.util.concurrent.Future<?> future); }
}
