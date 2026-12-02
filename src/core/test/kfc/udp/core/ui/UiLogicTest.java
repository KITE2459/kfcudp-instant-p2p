package kfc.udp.core.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class UiLogicTest {

    /** 글자마다 폭 1. */
    private static final TextMeasure M = new TextMeasure() {
        @Override public int width(String s) { return s.length(); }
        @Override public String trim(String s, int w) { return s.substring(0, Math.max(0, Math.min(w, s.length()))); }
    };

    @Test
    void 낱말_단위로_나누고_긴_낱말은_끊는다() {
        assertEquals(List.of("ab cd", "ef"), TextWrap.words(M, "ab cd ef", 5));
        assertEquals(List.of("abcde", "fg", ""), TextWrap.words(M, "abcdefg\n", 5));
    }

    @Test
    void 제목은_두_줄_다음은_줄임() {
        assertArrayEquals(new String[] {"short", ""}, TextWrap.twoLines(M, "short", 10, 10, 0));
        assertArrayEquals(new String[] {"hello", "world"}, TextWrap.twoLines(M, "hello world", 8, 8, 0));
        assertEquals("fghij k…", TextWrap.twoLines(M, "abcde fghij klmnop", 8, 8, 0)[1]);
    }

    @Test
    void 스크롤_막대의_손잡이와_끌기() {
        Scrollbar b = new Scrollbar(100, 200, 40, 10, 0);
        assertEquals(50, b.thumbLength());
        assertEquals(100, b.thumbStart());
        assertEquals(30, b.indexAt(10_000));
        assertEquals(0, b.indexAt(-10_000));
        assertEquals(1, b.scrolled(-1));
        assertEquals(0, b.scrolled(1));
        assertEquals(250, new Scrollbar(100, 200, 40, 10, 30).thumbStart());
        assertEquals(0, new Scrollbar(0, 100, 5, 10, 0).indexAt(50), "다 보이면 안 움직인다");
    }

    @Test
    void 문서의_장_목록_표_링크() {
        List<DocLayout.Block> blocks = DocLayout.parse("# 제목\n## 첫 장\n- 항목\n\n|a|b|\n|-|-|\n|키|값|\nhttps://x.test/a.\n");
        DocLayout.Result r = DocLayout.layout(blocks, 100, M);
        assertEquals(List.of("첫 장"), r.chapters());
        assertTrue(r.lines().stream().anyMatch(l -> l.text().contains("키 §8—§r 값")));
        assertEquals("https://x.test/a", r.lines().stream().flatMap(l -> l.links().stream()).findFirst().orElseThrow().url());
        assertTrue(r.height() > 0);
    }
}
