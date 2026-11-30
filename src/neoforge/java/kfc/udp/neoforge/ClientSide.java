// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package kfc.udp.neoforge;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 클라이언트 수신 — 전용 서버에서는 불리지 않는 클래스(수신자가 서버로 가는 페이로드만 받는다). */
final class ClientSide {
    private ClientSide() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void dispatch(CustomPacketPayload payload, IPayloadContext ctx) {
        ClientPlayNetworking.PlayPayloadHandler h = (ClientPlayNetworking.PlayPayloadHandler) Net.clientHandlers.get(payload.type().id());
        Net.LOG.debug("[net] 클라 수신 {} 핸들러={}", payload.type().id(), h != null);
        if (h != null) h.receive(payload, () -> net.minecraft.client.Minecraft.getInstance());
    }
}
