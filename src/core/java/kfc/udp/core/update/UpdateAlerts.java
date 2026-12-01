package kfc.udp.core.update;

/** 새 버전 알림을 언제 확인하고 언제 다시 띄울지. */
public final class UpdateAlerts {

    static final long HINT_MIN_GAP_MS = 60_000;
    /** 힌트와 관문(방 열기·접속)이 거의 동시에 와도 두 번 띄우지 않는다. */
    static final long REPEAT_MIN_GAP_MS = 5_000;

    private long lastHintMs = Long.MIN_VALUE / 2;
    private long lastAnnounceMs = Long.MIN_VALUE / 2;
    private String announced = "";

    /** "새 버전이 있을 수 있다"는 신호로 서버에 확인해도 되는가 — 분당 한 번. */
    public synchronized boolean takeHint(long now) {
        if (now - lastHintMs < HINT_MIN_GAP_MS) return false;
        lastHintMs = now;
        return true;
    }

    /** 지금 {@code version} 을 알려야 하는가: 처음 보는 버전이거나, 매번 알리는 자리({@code always})에서 방금 알린 게 아니면. */
    public synchronized boolean takeAnnounce(String version, boolean always, long now) {
        if (version.equals(announced) && !(always && now - lastAnnounceMs > REPEAT_MIN_GAP_MS)) return false;
        announced = version;
        lastAnnounceMs = now;
        return true;
    }
}
