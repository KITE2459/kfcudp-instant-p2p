package kfc.udp.core;

import java.util.Objects;

/**
 * 코어가 바깥(설정·인증·번역·호스트 이벤트)과 닿는 단 하나의 문 — 클라이언트 모드, Fabric 서버 모드, Paper·Velocity 어댑터가 시작할 때
 * 자기 {@link CoreEnv} 를 한 번 {@link #install 설치}한다. 코어 안의 코드는 마인크래프트 클래스 대신 {@code Core.env()} 만 본다.
 */
public final class Core {

    private static volatile CoreEnv env;

    private Core() {}

    /** 시작할 때 한 번 — 코어의 어떤 클래스보다 먼저 부른다. */
    public static void install(CoreEnv e) {
        env = Objects.requireNonNull(e, "env");
    }

    public static CoreEnv env() {
        CoreEnv e = env;
        if (e == null) throw new IllegalStateException("Core.install(CoreEnv) 를 먼저 불러야 한다");
        return e;
    }

    /** 설치돼 있는지 — 설치 전에 불릴 수 있는 곳(정적 초기화 등)이 확인할 때만 쓴다. */
    public static boolean installed() {
        return env != null;
    }
}
