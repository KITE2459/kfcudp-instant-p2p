package kfc.udp.core.room;

/** 방 만들기 마법사의 단계와 이동 — 비공개 방이면 태그 단계를 건너뛴다. */
public final class WizardSteps {

    public enum Step {
        ROOM("room"), TAGS("tags"), STREAMERS("streamers"), GAME("game"), CONFIRM("confirm");

        /** 번역 키 조각. */
        public final String key;

        Step(String key) {
            this.key = key;
        }
    }

    private WizardSteps() {}

    public static boolean skipped(Step s, boolean publicRoom) {
        return s == Step.TAGS && !publicRoom;
    }

    /** 보이는 단계의 수. */
    public static int count(boolean publicRoom) {
        int n = 0;
        for (Step s : Step.values()) if (!skipped(s, publicRoom)) n++;
        return n;
    }

    /** 보이는 단계 중 {@code step} 이 몇 번째인지(1부터). */
    public static int index(Step step, boolean publicRoom) {
        int n = 0;
        for (Step s : Step.values()) {
            if (skipped(s, publicRoom)) continue;
            n++;
            if (s == step) break;
        }
        return n;
    }

    /** 다음({@code dir} = 1)·이전(-1) 단계. 끝이면 그대로. */
    public static Step move(Step step, int dir, boolean publicRoom) {
        Step[] all = Step.values();
        for (int i = step.ordinal() + dir; i >= 0 && i < all.length; i += dir) {
            if (!skipped(all[i], publicRoom)) return all[i];
        }
        return step;
    }
}
