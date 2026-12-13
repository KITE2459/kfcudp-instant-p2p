package kfc.udp.core.server;

import java.util.List;

/** 콘솔 명령 {@code /p2p …} 이 부르는 서비스 동작 — {@link ServerRoomService} 가 구현하고, 시험에서는 가짜로 바꾼다. */
public interface P2pService {
    List<String> status();

    void start() throws Exception;

    void stop();

    /** {@code p2p open|close} — 이번 실행 동안만 방을 열거나 닫는다. 서버를 켤 때는 설정의 enabled 만 본다(닫은 것은 남지 않는다). */
    List<String> setOpen(boolean on);

    String regenerateCode() throws Exception;

    List<String> loginStart();

    List<String> logout();

    List<String> consentInfo();

    List<String> consentAccept();

    List<String> ipBan(String player);

    List<String> ipUnban(String tag);

    List<String> ipList();
}
