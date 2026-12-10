package kfc.udp.core.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 약관·릴리스 노트 화면의 본문: 마크다운 일부("## " 장, "### " 절, "- " 목록, "1. " 번호, "| a | b |" 표, "> " 머리말, **굵게**, https 링크)를 읽어
 * 열 폭에 맞는 줄들로 만든다. 서식은 마인크래프트 서식 코드(§)로 적는다. 그리기·입력은 클라이언트의 {@code DocScreen}.
 */
public final class DocLayout {

    public static final int LINE_H = 11;
    public static final int C_FG = 0xFFFFFFFF, C_LABEL = 0xFFE0E0E0, C_MUTED = 0xFFA0A0A0, C_YELLOW = 0xFFFFFF55;
    // 본문 안 **굵게** 는 흰색 굵게 — 색 코드가 서식을 지우므로 색을 먼저 둔다. §r 은 줄의 기본색으로 되돌린다.
    private static final String BOLD_WHITE = "§f§l", BOLD = "§l", RESET = "§r", LINK = "§b§n";
    private static final Pattern ORDERED = Pattern.compile("^(\\d+)\\. (.*)$");
    // 링크 낱말 — 끝의 문장 부호는 링크에서 떼어 보통 글자로 그린다
    private static final Pattern URL = Pattern.compile("^(https?://\\S+?)([.,;:!?)\\]]*)$");

    public enum Kind { META, H2, H3, PARA, BULLET, ORDERED, GAP }

    /** 파일 한 줄(또는 표 한 행) — marker 는 목록 앞의 "·" 나 "1." */
    public record Block(Kind kind, String text, String marker) {}

    /** 줄 안의 링크 — x 는 그 줄 왼쪽에서, url 은 화면에 보이는 글자 그대로. */
    public record Link(int x, int w, String url) {}

    /** 나눈 뒤의 한 줄 — x 는 본문 열 왼쪽에서, y 는 본문 맨 위에서. */
    public record Line(String text, int x, int y, int color, List<Link> links) {}

    /** {@code chapters} 는 목차(장 제목), {@code chapterY} 는 각 장의 y. */
    public record Result(List<Line> lines, List<String> chapters, List<Integer> chapterY, int height) {}

    private record Seg(String text, boolean bold) {}

    private record Wrapped(String text, List<Link> links) {}

    private DocLayout() {}

    public static List<Block> parse(String src) {
        List<Block> out = new ArrayList<>();
        String[] rows = src.split("\r?\n", -1);
        int tableRow = 0;
        for (int i = 0; i < rows.length; i++) {
            String l = rows[i];
            if (i == 0 && l.startsWith("# ")) continue; // 문서 제목 — 화면 제목(lang)이 대신한다
            if (!l.startsWith("|")) tableRow = 0;
            if (l.isBlank()) {
                if (!out.isEmpty() && out.get(out.size() - 1).kind() != Kind.GAP) out.add(new Block(Kind.GAP, "", ""));
                continue;
            }
            if (l.strip().equals("---")) continue;
            Matcher m = ORDERED.matcher(l);
            if (l.startsWith("## ")) out.add(new Block(Kind.H2, l.substring(3), ""));
            else if (l.startsWith("### ")) out.add(new Block(Kind.H3, l.substring(4), ""));
            else if (l.startsWith(">")) out.add(new Block(Kind.META, l.substring(1).strip(), ""));
            else if (l.startsWith("- ")) out.add(new Block(Kind.BULLET, l.substring(2), "·"));
            else if (m.matches()) out.add(new Block(Kind.ORDERED, m.group(2), m.group(1) + "."));
            else if (l.startsWith("|")) {
                // 표는 "· 항목 — 값" 목록으로 — 첫 행(머리)과 "|---|" 구분 행은 건너뛴다
                tableRow++;
                List<String> cells = new ArrayList<>();
                for (String c : l.split("\\|")) if (!c.isBlank()) cells.add(c.strip());
                if (tableRow == 1 || cells.isEmpty() || cells.stream().allMatch(c -> c.matches("-+"))) continue;
                out.add(new Block(Kind.BULLET, String.join(" §8—§r ", cells), "·"));
            } else out.add(new Block(Kind.PARA, l, ""));
        }
        while (!out.isEmpty() && out.get(out.size() - 1).kind() == Kind.GAP) out.remove(out.size() - 1);
        return out;
    }

    public static Result layout(List<Block> blocks, int colW, TextMeasure m) {
        List<Line> lines = new ArrayList<>();
        List<String> chapters = new ArrayList<>();
        List<Integer> chapterY = new ArrayList<>();
        int bulletIndent = m.width("· "), orderedIndent = m.width("00. ");
        int y = 0;
        for (int i = 0; i < blocks.size(); i++) {
            Block b = blocks.get(i);
            switch (b.kind()) {
                case GAP -> y += 4;
                case H2 -> {
                    if (i > 0) y += 8;
                    chapters.add(b.text().replace("**", ""));
                    chapterY.add(y);
                    y = put(lines, wrap(m, inline(b.text()), colW, BOLD), 0, y, C_YELLOW) + 4;
                }
                case H3 -> y = put(lines, wrap(m, inline(b.text()), colW, BOLD), 0, y + 4, C_FG) + 3;
                case META -> y = put(lines, wrap(m, inline(b.text()), colW, null), 0, y, C_MUTED);
                case PARA -> y = put(lines, wrap(m, inline(b.text()), colW, null), 0, y, C_LABEL) + 1;
                case BULLET, ORDERED -> {
                    int indent = b.kind() == Kind.ORDERED ? orderedIndent : bulletIndent;
                    lines.add(new Line(b.marker(), 0, y, C_LABEL, List.of()));
                    y = put(lines, wrap(m, inline(b.text()), colW - indent, null), indent, y, C_LABEL) + 2;
                }
            }
        }
        return new Result(lines, chapters, chapterY, y);
    }

    private static int put(List<Line> lines, List<Wrapped> wrapped, int x, int y, int color) {
        for (Wrapped s : wrapped) {
            lines.add(new Line(s.text(), x, y, color, s.links()));
            y += LINE_H;
        }
        return y;
    }

    private static List<Seg> inline(String s) {
        List<Seg> out = new ArrayList<>();
        String[] parts = s.split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) if (!parts[i].isEmpty()) out.add(new Seg(parts[i], i % 2 == 1));
        return out;
    }

    // 띄어쓰기 단위로 줄을 나누고, 한 줄보다 긴 낱말은 글자 단위로 끊는다. 굵게는 낱말마다 서식 코드를 붙여 줄이 바뀌어도 이어진다.
    // forced 가 있으면(장·절 제목) 모든 낱말에 그 서식을 붙인다. 링크 낱말은 밑줄로 그리고 줄 안 자리를 적어 둔다 — 링크는 끊지 않는다.
    private static List<Wrapped> wrap(TextMeasure m, List<Seg> segs, int maxW, String forced) {
        List<Wrapped> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        List<Link> links = new ArrayList<>();
        int lineW = 0, spaceW = m.width(" ");
        boolean space = false;
        for (Seg seg : segs) {
            String pre = forced != null ? forced : seg.bold() ? BOLD_WHITE : "";
            String post = pre.isEmpty() ? "" : RESET;
            String[] words = seg.text().split(" ", -1);
            for (int i = 0; i < words.length; i++) {
                if (i > 0) space = true;
                String word = words[i];
                if (word.isEmpty()) continue;
                Matcher url = URL.matcher(word);
                boolean isLink = url.matches();
                String shown = isLink
                        ? LINK + url.group(1) + RESET + (url.group(2).isEmpty() ? "" : pre + url.group(2) + post)
                        : pre + word + post;
                int w = m.width(shown);
                int sep = space && line.length() > 0 ? spaceW : 0;
                space = false;
                if (lineW + sep + w > maxW && line.length() > 0) {
                    out.add(new Wrapped(line.toString(), List.copyOf(links)));
                    line.setLength(0);
                    links.clear();
                    lineW = 0;
                    sep = 0;
                }
                if (isLink) {
                    links.add(new Link(lineW + sep, m.width(LINK + url.group(1) + RESET), url.group(1)));
                } else {
                    String rest = word;
                    while (line.length() == 0 && rest.length() > 1 && m.width(pre + rest + post) > maxW) {
                        int n = 1;
                        while (n < rest.length() - 1 && m.width(pre + rest.substring(0, n + 1) + post) <= maxW) n++;
                        out.add(new Wrapped(pre + rest.substring(0, n) + post, List.of()));
                        rest = rest.substring(n);
                    }
                    shown = pre + rest + post;
                    w = m.width(shown);
                }
                if (sep > 0) line.append(' ');
                line.append(shown);
                lineW += sep + w;
            }
        }
        if (line.length() > 0 || out.isEmpty()) out.add(new Wrapped(line.toString(), List.copyOf(links)));
        return out;
    }
}
