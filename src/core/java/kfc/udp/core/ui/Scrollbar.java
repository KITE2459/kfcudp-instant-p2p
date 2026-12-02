package kfc.udp.core.ui;

/**
 * 스크롤 막대의 계산 — 세로·가로 공통. {@code start} 는 트랙의 시작 좌표, {@code track} 은 길이, {@code total} 줄(칸) 중 {@code visible} 개가 보이고
 * 지금 {@code index} 번째부터다.
 */
public record Scrollbar(int start, int track, int total, int visible, int index) {

    public static final int MIN_THUMB = 10;

    public int maxIndex() {
        return Math.max(0, total - visible);
    }

    public int thumbLength() {
        return Math.max(MIN_THUMB, track * visible / total);
    }

    public int thumbStart() {
        return start + (track - thumbLength()) * index / Math.max(1, total - visible);
    }

    /** 손잡이 가운데를 {@code pos} 로 끌었을 때의 첫 줄. 넘길 것이 없으면 지금 값. */
    public int indexAt(double pos) {
        int max = maxIndex();
        if (max <= 0) return index;
        int thumb = thumbLength();
        double rel = (pos - start - thumb / 2.0) / (track - thumb);
        return Math.max(0, Math.min(max, (int) Math.round(rel * max)));
    }

    /** 휠 한 칸에 한 줄. */
    public int scrolled(double amount) {
        return Math.max(0, Math.min(maxIndex(), index - (int) Math.signum(amount)));
    }
}
