package kfc.udp.server;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import java.nio.charset.StandardCharsets;

/**
 * Velocity 뒤의 백엔드(role=backend)가 방장 기록을 프록시로 보내는 통로 — 플러그인 메시지 채널 {@code instant-p2p:hostlog}, 본문은 UTF-8 JSON 그대로(길이
 * 접두사 없음). 프록시의 Velocity 플러그인이 이 채널을 가로채 방장 연결로 올리고 접속자에게는 전달하지 않는다. 플러그인 메시지는 접속자 연결을 타고
 * 가므로, 이 채널을 듣는 접속자(프록시가 채널을 등록한 쪽)가 없으면 쌓아 두었다(최대 500건) 다음에 보낸다.
 */
final class ProxyChannel {

    private ProxyChannel() {}

    private static final kfc.udp.core.server.ProxyOutbox outbox = new kfc.udp.core.server.ProxyOutbox();

    //? if >=26.1 {
    /*record Payload(String json) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
        static final Type<Payload> ID = new Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("instant-p2p", "hostlog"));
        static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.FriendlyByteBuf, Payload> CODEC = net.minecraft.network.codec.StreamCodec.of(
                (buf, value) -> buf.writeBytes(value.json().getBytes(StandardCharsets.UTF_8)),
                buf -> {
                    byte[] b = new byte[buf.readableBytes()];
                    buf.readBytes(b);
                    return new Payload(new String(b, StandardCharsets.UTF_8));
                });

        @Override public Type<? extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> type() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Payload.ID, Payload.CODEC);
    }

    // 서버 스레드에서 부른다(json 이 null 이면 쌓인 것만 보낸다).
    static void send(net.minecraft.server.MinecraftServer s, String json) {
        outbox.add(json);
        for (var p : s.getPlayerList().getPlayers()) {
            if (!ServerPlayNetworking.canSend(p, Payload.ID)) continue; // 프록시가 이 채널을 등록한 연결만 — 아니면 접속자에게 새어 나간다
            outbox.drain(m -> {
                ServerPlayNetworking.send(p, new Payload(m));
                return true;
            });
            return;
        }
    }
    *///?} else {
    record Payload(String json) implements net.minecraft.network.packet.CustomPayload {
        static final Id<Payload> ID = new Id<>(net.minecraft.util.Identifier.of("instant-p2p", "hostlog"));
        static final net.minecraft.network.codec.PacketCodec<net.minecraft.network.PacketByteBuf, Payload> CODEC = net.minecraft.network.codec.PacketCodec.of(
                (value, buf) -> buf.writeBytes(value.json().getBytes(StandardCharsets.UTF_8)),
                buf -> {
                    byte[] b = new byte[buf.readableBytes()];
                    buf.readBytes(b);
                    return new Payload(new String(b, StandardCharsets.UTF_8));
                });

        @Override public Id<? extends net.minecraft.network.packet.CustomPayload> getId() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.playS2C().register(Payload.ID, Payload.CODEC);
    }

    /** 서버 스레드에서 부른다. */
    static void send(net.minecraft.server.MinecraftServer s, String json) {
        outbox.add(json);
        for (var p : s.getPlayerManager().getPlayerList()) {
            if (!ServerPlayNetworking.canSend(p, Payload.ID)) continue; // 프록시가 이 채널을 등록한 연결만 — 아니면 접속자에게 새어 나간다
            outbox.drain(m -> {
                ServerPlayNetworking.send(p, new Payload(m));
                return true;
            });
            return;
        }
    }
    //?}
}
