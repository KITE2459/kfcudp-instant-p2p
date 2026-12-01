package kfc.udp.core.game;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 방장의 (내장) 서버 — 기능 로직이 서버 객체에 하는 일의 전부. */
public interface GameServer {
    Optional<GamePlayer> player(UUID id);

    List<GamePlayer> players();

    /** 서버 스레드에서 실행한다. */
    void execute(Runnable r);

    /** 서버 명령을 콘솔 권한으로 실행한다(버전마다 다른 API 를 피하려고 게임 모드·텔레포트는 명령으로 한다). */
    void runCommand(String command);

    boolean isOperator(UUID id, String name);

    /** {@code to} 의 탭 목록에서 이 사람들을 뺀다. */
    void removeFromTabList(GamePlayer to, Collection<UUID> ids);

    /** 모든 사람의 탭 목록에 이 사람을 (다시) 나타낸다. */
    void addToTabListForAll(UUID id);

    /** 내보낸다(번역 키 + 영어 대체 문구). */
    void kick(GamePlayer p, String key, String fallback, Object... args);

    void kickByName(String name, String key, String fallback);

    /** 화면 위 한 줄(액션바). */
    void overlay(GamePlayer p, String key, String fallback);

    void overlayByName(String name, String key, String fallback);

    /** 방장에게만 "참여했습니다 [허용] [내보내기]" 안내를 보낸다. {@code joinMessage} 는 바닐라가 만든 참여 안내. */
    void sendHoldNotice(GamePlayer host, Object joinMessage, String name);
}
