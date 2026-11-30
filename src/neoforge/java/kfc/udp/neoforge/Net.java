// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package kfc.udp.neoforge;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 페이로드 등록·수신 — 공유 코드는 Fabric 방식(생성자 시점에 타입 등록 → 수신 핸들러 등록)으로 부르고, 여기서 모아 두었다가 NeoForge 의
 * RegisterPayloadHandlersEvent 때 한꺼번에 넘긴다. 핸들러는 호출 때 이름으로 찾는다(등록 시점과 무관하게 동작).
 * 모두 <b>선택(optional)</b> 채널이다 — 모드가 없는 상대(바닐라·Fabric 서버)와도 접속은 되어야 한다.
 */
public final class Net {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("instant-p2p/net");
    private static final boolean VERBOSE = Boolean.getBoolean("kfcudp.debug.net"); // 시험 때만 INFO 로 보인다(-Dkfcudp.debug.net=true)

    static void log(String msg, Object... args) {
        if (VERBOSE) LOG.info(msg, args);
        else LOG.debug(msg, args);
    }
    private record Type(CustomPacketPayload.Type<?> type, StreamCodec<? super RegistryFriendlyByteBuf, ?> codec, boolean toClient) {}

    private static final List<Type> types = new ArrayList<>();
    public static final Map<Identifier, ServerPlayNetworking.PlayPayloadHandler<?>> serverHandlers = new ConcurrentHashMap<>();
    public static final Map<Identifier, Object> clientHandlers = new ConcurrentHashMap<>();

    private Net() {}

    public static synchronized void addType(CustomPacketPayload.Type<?> type, StreamCodec<? super RegistryFriendlyByteBuf, ?> codec, boolean toClient) {
        types.add(new Type(type, codec, toClient));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static synchronized void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        log("[net] 페이로드 {}개 등록(서버 핸들러 {}, 클라 핸들러 {})", types.size(), serverHandlers.size(), clientHandlers.size());
        for (Type t : types) {
            CustomPacketPayload.Type type = t.type();
            StreamCodec codec = t.codec();
            if (t.toClient()) registrar.playToClient(type, codec, (payload, ctx) -> ClientSide.dispatch((CustomPacketPayload) payload, ctx));
            else registrar.playToServer(type, codec, (payload, ctx) -> dispatchServer((CustomPacketPayload) payload, ctx));
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void dispatchServer(CustomPacketPayload payload, IPayloadContext ctx) {
        ServerPlayNetworking.PlayPayloadHandler h = serverHandlers.get(payload.type().id());
        log("[net] 서버 수신 {} 핸들러={}", payload.type().id(), h != null);
        if (h == null || !(ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        h.receive(payload, () -> sp);
    }
}
