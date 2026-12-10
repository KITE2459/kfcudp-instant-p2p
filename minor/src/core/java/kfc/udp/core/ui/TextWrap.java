package kfc.udp.core.ui;

import java.util.ArrayList;
import java.util.List;

/** 서식 없는 글의 줄 나누기. */
public final class TextWrap {

    private TextWrap() {}

    /** 낱말 단위로 나누고, 한 줄보다 긴 낱말은 글자 단위로 끊는다. 원문의 줄바꿈은 지킨다. */
    public static List<String> words(TextMeasure m, String text, int w) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String cand = line.length() == 0 ? word : line + " " + word;
                if (m.width(cand) <= w) {
                    line.setLength(0);
                    line.append(cand);
                    continue;
                }
                if (line.length() > 0) out.add(line.toString());
                line.setLength(0);
                String rest = word;
                while (m.width(rest) > w) {
                    String head = m.trim(rest, w);
                    if (head.isEmpty()) head = rest.substring(0, rest.offsetByCodePoints(0, 1));
                    out.add(head);
                    rest = rest.substring(head.length());
                }
                line.append(rest);
            }
            out.add(line.toString());
        }
        return out;
    }

    /**
     * 방 제목을 두 줄로: 첫 줄(w1)에 안 들어가면 넘친 만큼을 둘째 줄(w2)로 내리고, 둘째 줄도 넘치면 …로 줄인다. {@code tagW} 는 마지막 줄 끝에 붙는 표식 폭.
     */
    public static String[] twoLines(TextMeasure m, String title, int w1, int w2, int tagW) {
        if (m.width(title) <= w1 - tagW) return new String[] {title, ""};
        String first = m.trim(title, w1);
        int cut = first.length();
        if (cut >= title.length()) return new String[] {title, ""}; // 제목은 첫 줄에 들어가고 표식만 안 들어간다
        int sp = first.lastIndexOf(' ');
        if (sp > cut / 4) { // 단어 중간에서 끊기지 않게(공백 없는 한글은 글자 단위)
            cut = sp;
            first = title.substring(0, sp);
        }
        return new String[] {first, m.ellipsis(title.substring(cut).stripLeading(), w2 - tagW)};
    }
}
