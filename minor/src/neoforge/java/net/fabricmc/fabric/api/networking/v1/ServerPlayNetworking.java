// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.networking.v1;

import kfc.udp.neoforge.Net;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ServerPlayNetworking {
    private ServerPlayNetworking() {}

    public interface PlayPayloadHandler<T extends CustomPacketPayload> { void receive(T payload, Context context); }

    public interface Context { ServerPlayer player(); }

    public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
        return Net.serverHandlers.put(type.id(), handler) == null;
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        // 상대(바닐라·Fabric 접속자)가 이 채널을 모르면 보내지 않는다 — NeoForge 1.21.0 은 모르는 채널로 보내면 예외(Payload may not be sent to the client)를 던진다.
        if (player.connection.hasChannel(payload.type().id())) PacketDistributor.sendToPlayer(player, payload);
    }

    public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return player.connection.hasChannel(type.id());
    }
}
