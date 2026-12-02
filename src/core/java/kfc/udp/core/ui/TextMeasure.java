package kfc.udp.core.ui;

/** 글자 폭을 아는 쪽(게임의 글꼴) — 줄 나누기·줄임 계산이 이것만 쓴다. */
public interface TextMeasure {

    int width(String s);

    /** 앞에서부터 폭 {@code w} 에 들어가는 만큼. */
    String trim(String s, int w);

    /** 폭에 안 들어가면 끝을 …로 줄인다. */
    default String ellipsis(String s, int w) {
        return width(s) <= w ? s : trim(s, w - width("…")) + "…";
    }
}
