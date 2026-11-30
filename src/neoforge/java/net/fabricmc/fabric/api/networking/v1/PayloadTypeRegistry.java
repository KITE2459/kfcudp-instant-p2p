// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.networking.v1;

import kfc.udp.neoforge.Net;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 페이로드 타입 등록 — NeoForge 는 이벤트 때 한꺼번에 등록하므로 모아 두었다가 {@link Net} 이 넘긴다. 이름은 Fabric API 의 두 판(playS2C/playC2S, clientboundPlay/serverboundPlay)을 모두 둔다. 진짜는 인터페이스다. */
public interface PayloadTypeRegistry {
    static PayloadTypeRegistry clientboundPlay() { return new Impl(true); }

    static PayloadTypeRegistry serverboundPlay() { return new Impl(false); }

    static PayloadTypeRegistry playS2C() { return clientboundPlay(); }

    static PayloadTypeRegistry playC2S() { return serverboundPlay(); }

    <T extends CustomPacketPayload> CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, T> register(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec);

    final class Impl implements PayloadTypeRegistry {
        private final boolean toClient;

        Impl(boolean toClient) { this.toClient = toClient; }

        @Override @SuppressWarnings({"unchecked", "rawtypes"})
        public <T extends CustomPacketPayload> CustomPacketPayload.TypeAndCodec<RegistryFriendlyByteBuf, T> register(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            Net.addType(type, codec, toClient);
            return new CustomPacketPayload.TypeAndCodec(type, codec);
        }
    }
}
