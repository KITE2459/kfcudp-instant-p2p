package kfc.udp.server;

import kfc.udp.core.hostlog.HostEventLog;
import kfc.udp.core.server.ServerRoomService;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import java.util.function.Supplier;

/**
 * Fabric 전용 서버의 방장 기록 수집 — 클라이언트 모드의 기록({@link HostEventLog})과 같은 종류·같은 모양이다. 믹스인 없이 Fabric API 이벤트로 잡히는 것: 접속·퇴장,
 * 채팅, 귓속말·{@code /say} 같은 채팅성 명령(본문까지), 블록 부수기·보관함 열기·사망({@link HostEvents}). 명령어 전체·표지판 글·책·모루·블록 놓기는 이벤트가
 * 없어 믹스인이 필요하다(클라이언트 모드는 믹스인으로 잡는다) — 서버용 믹스인은 따로 붙인다.
 * 프록시 뒤 백엔드(role=backend)이면 접속·퇴장은 프록시가 만들므로 건너뛴다. 방이 안 열려 있으면 HostEventLog 가 버린다.
 */
final class ServerHostLog {

    private ServerHostLog() {}

    static void register(Supplier<ServerRoomService> service) {
        HostEvents.register(); // 블록 부수기·보관함 열기·사망
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (backend(service)) ProxyChannel.send(server, null); // 접속자가 없어 못 보낸 기록이 있으면 이제 보낸다
            if (!backend(service))
                HostEventLog.join(HostEvents.profileId(handler.player.getGameProfile()).toString(), HostEvents.profileName(handler.player.getGameProfile()));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (!backend(service))
                HostEventLog.leave(HostEvents.profileId(handler.player.getGameProfile()).toString(), HostEvents.profileName(handler.player.getGameProfile()));
        });
        // 플레이어 채팅 한 줄(서명된 메시지가 서버에서 전달된 뒤)
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
                HostEventLog.chat(HostEvents.profileId(sender.getGameProfile()).toString(), HostEvents.profileName(sender.getGameProfile()), contentOf(message), false));
        // 귓속말(/msg)·/say·/me 처럼 채팅 형식으로 나가는 명령 — 귓속말은 대상이 있다
        ServerMessageEvents.COMMAND_MESSAGE.register((message, source, params) -> {
            var p = source.getPlayer();
            if (p == null) return;
            HostEventLog.command(HostEvents.profileId(p.getGameProfile()).toString(), HostEvents.profileName(p.getGameProfile()),
                    (params.targetName().isPresent() ? "msg " : "say ") + contentOf(message));
        });
    }

    private static boolean backend(Supplier<ServerRoomService> service) {
        ServerRoomService s = service.get();
        return s != null && s.isBackend();
    }

    //? if >=26.1 {
    /*private static String contentOf(net.minecraft.network.chat.PlayerChatMessage m) {
        return m.decoratedContent().getString();
    }
    *///?} else {
    private static String contentOf(net.minecraft.network.message.SignedMessage m) {
        return m.getContent().getString();
    }
    //?}
}
