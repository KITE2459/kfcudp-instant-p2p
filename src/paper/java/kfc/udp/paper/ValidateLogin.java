package kfc.udp.paper;

import io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent;
import kfc.udp.core.server.ServerRoomService;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.net.InetSocketAddress;
import java.util.function.Supplier;

/**
 * 로그인 검증 단계(월드에 들어오기 전)에서 IP 밴을 확인한다 — 입장·퇴장 메시지가 뜨지 않는다. 이 이벤트가 없는 옛 Paper 에서는 이 클래스를 등록하지
 * 않는다(KfcudpPaper.registerLoginCheck 가 클래스 유무를 보고 고른다).
 */
final class ValidateLogin implements Listener {

    private final Supplier<ServerRoomService> service;

    ValidateLogin(Supplier<ServerRoomService> service) {
        this.service = service;
    }

    @EventHandler
    public void onValidate(PlayerConnectionValidateLoginEvent e) {
        ServerRoomService svc = service.get();
        if (svc == null || !(e.getConnection().getClientAddress() instanceof InetSocketAddress a)) return;
        String why = svc.loginCheck(a.getPort());
        if (why != null) e.kickMessage(Component.text(why));
    }
}
