package kfc.udp.core.room;

/** 클라이언트 틱 따라가기의 계산 — 서버 틱이 20보다 빠를 때만, 서버보다 빠르지 않게, 100까지. */
public final class ClientTickRate {
    public static final int VANILLA = 20, LIMIT = 100; // 그 위는 이동·입력 패킷이 너무 많아진다

    private ClientTickRate() {}

    /** 이번 틱 간격(ms). vanillaMillis 는 바닐라가 정한 값. */
    public static float targetMillis(float vanillaMillis, float serverMillis, boolean follow) {
        if (!follow || serverMillis >= vanillaMillis) return vanillaMillis;
        return Math.max(serverMillis, 1000f / LIMIT);
    }

    /** 방장에게 알릴 값 — 잰 구간의 초당 틱 수(실측). */
    public static int measured(int ticks, long elapsedMillis) {
        return elapsedMillis <= 0 ? VANILLA : Math.min(LIMIT, Math.round(ticks * 1000f / elapsedMillis));
    }
}
