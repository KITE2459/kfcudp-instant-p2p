// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.client.networking.v1;

import kfc.udp.neoforge.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//? if >=1.21.7 {
/*import net.neoforged.neoforge.client.network.ClientPacketDistributor;
*///?} else {
import net.neoforged.neoforge.network.PacketDistributor;
//?}

public final class ClientPlayNetworking {
    private ClientPlayNetworking() {}

    public interface PlayPayloadHandler<T extends CustomPacketPayload> { void receive(T payload, Context context); }

    public interface Context { Minecraft client(); }

    public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
        return Net.clientHandlers.put(type.id(), handler) == null;
    }

    public static void send(CustomPacketPayload payload) {
        // 서버가 이 채널을 모르면(Paper·바닐라) 보내지 않는다 — NeoForge 는 예외(Payload may not be sent to the server)를 던지고, 접속 처리 중이면 연결이 끊긴다.
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null || !connection.hasChannel(payload.type().id())) return;
        //? if >=1.21.7 {
        /*ClientPacketDistributor.sendToServer(payload);
        *///?} else {
        PacketDistributor.sendToServer(payload);
        //?}
    }
}
