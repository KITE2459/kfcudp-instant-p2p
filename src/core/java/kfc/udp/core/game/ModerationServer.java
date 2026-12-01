package kfc.udp.core.game;

import java.util.Optional;
import java.util.UUID;

/** 방장의 서버에서 관리 명령(밴·킥·OP·추방)이 추가로 하는 일. */
public interface ModerationServer extends GameServer {

    /** 접속 중이 아닌 사람도 이름으로 찾은 계정. */
    record Profile(UUID id, String name) {}

    /** LAN(방)이 열려 있는가. */
    boolean hosting();

    boolean isHost(UUID id, String name);

    Optional<GamePlayer> playerByName(String name);

    /** 계정 캐시·모장 조회로 이름을 계정으로(서버 스레드에서 블로킹, 바닐라 ban 과 같다). 없으면 empty. */
    Optional<Profile> lookupProfile(String name);

    /** 번역 키 없이 만든 문장으로 내보낸다. */
    void kickLiteral(GamePlayer p, String text);

    /** 번역 키의 인자가 행위자 이름(접속 중이 아니면 "?")인 문장으로 내보낸다. */
    void kickNaming(GamePlayer target, String translationKey, UUID actor);

    /** 월드의 OP 목록에 지정한 레벨로 올린다(명령어 트리도 갱신). */
    void grantOp(Profile p, int level);

    void revokeOp(Profile p);
}
