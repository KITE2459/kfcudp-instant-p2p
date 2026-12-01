package kfc.udp.core.game;

import java.util.UUID;

/**
 * 게임 안의 플레이어 한 명 — 마인크래프트 버전·매핑(Yarn/Mojang)에 상관없이 기능 로직이 필요로 하는 만큼만.
 * 구현(어댑터)은 버전 그룹마다 한 벌이고, 이 인터페이스 뒤에서만 마인크래프트 타입이 보인다.
 */
public interface GamePlayer {
    UUID id();

    String name();

    double x();

    double y();

    double z();

    float yaw();

    float pitch();

    boolean isSpectator();

    /** 관전 모드로 바꾼다. @return 실제로 바뀌었는가 */
    boolean setSpectator();

    boolean isInvisible();

    /**
     * 투명 표시를 켜거나 끈다 — 원래 투명 효과(포션)를 가진 사람은 끄라고 해도 투명으로 둔다(그 규칙은 어댑터가 안다).
     */
    void setHidden(boolean on);

    boolean cameraIsSelf();

    void resetCamera();

    void teleport(double x, double y, double z, float yaw, float pitch);

    /** 이 사람 화면에 채팅 한 줄(이미 만들어진 메시지 객체 — 버전별 Text/Component 는 어댑터가 푼다). */
    void sendChat(Object message);
}
