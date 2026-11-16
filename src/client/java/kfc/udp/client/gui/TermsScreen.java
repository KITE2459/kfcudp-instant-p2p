package kfc.udp.client.gui;

//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 규칙 및 이용 약관 전문 화면 — 동의 창의 [전문 보기], 방 목록 아래 줄의 책 아이콘, 방 만들기 확인 단계의 [약관 보기]가 연다.
 * 생김새는 꼴드가 고른 "약관 화면 시안 v1"(2026-11-15)을 따른다: 바닐라 목록 화면처럼 위에 제목, 가운데 스크롤 본문과 왼쪽 목차 칸,
 * 아래 버튼 하나([완료], 동의 창에서 열었으면 [돌아가기]). 좁은 창에서는 목차 칸을 접는다.
 * <p>
 * 본문은 모드 안의 assets/instant-p2p/terms/&lt;언어&gt;.txt 다. 어느 파일을 읽을지는 lang 키 instant-p2p.terms.file 이 정한다 — 버전마다
 * 이름이 다른 언어 API 를 쓰지 않으려고. 우리 lang 이 없는 언어는 바닐라 번역 대체(en_us)를 따라 영어판을 읽는다. 파일은 마크다운 일부만
 * 쓴다: "## " 장(목차에 실린다), "### " 절, "- " 목록, "1. " 번호 목록, "| a | b |" 표, "> " 머리말, **굵게**.
 * https:// 로 시작하는 낱말은 링크다(띄어쓰기로 떨어진 낱말로 쓴다) — 누르면 바닐라 링크 확인 창(열기·복사)이 뜬다.
 * 확장자를 .md 로 하지 않은 것은 .gitignore 가 *.md 를 무시해 CI 빌드에서 빠지기 때문이다.
 * <p>
 * 그리기는 {@link RoomWizardScreen}의 그리기 어댑터(Gfx)를 같이 쓰고, 클릭은 그 화면처럼 직전 프레임에 그린 자리로 판정한다. 굵게는 마크
 * 서식 코드(§l)로 그린다 — 글자 폭 계산(font.width)도 서식 코드를 알아서 처리한다.
 */
public class TermsScreen extends Screen {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-terms");

    // ---- 배치(마크 GUI 픽셀) — 머리·꼬리는 바닐라 목록 화면(HeaderAndFooterLayout)과 같은 33, 본문 열은 최대 300, 목차 칸 104 ----
    private static final int HEAD_H = 33, FOOT_H = 33, PAD_TOP = 6, PAD_BOTTOM = 10, SIDE = 20;
    private static final int TOC_W = 104, TOC_GAP = 12, TOC_ROW = 12, MAX_COL_W = 300, MIN_COL_W = 220, SB_GAP = 4;
    private static final int LINE_H = 11, BTN_W = 200, BTN_H = 20;

    private static final int C_FG = 0xFFFFFFFF, C_LABEL = 0xFFE0E0E0, C_MUTED = 0xFFA0A0A0, C_YELLOW = 0xFFFFFF55;
    // 본문 안 **굵게** 는 흰색 굵게 — 색 코드가 서식을 지우므로 색을 먼저 둔다. §r 은 줄의 기본색으로 되돌린다.
    private static final String BOLD_WHITE = "§f§l", BOLD = "§l", RESET = "§r", LINK = "§b§n", LINK_HOVER = "§f§n";
    private static final Pattern ORDERED = Pattern.compile("^(\\d+)\\. (.*)$");
    private static final Pattern FILE_CODE = Pattern.compile("[a-z]{2,3}_[a-z]{2,3}");
    // 링크 낱말 — 끝의 문장 부호(. , ) 등)는 링크에서 떼어 보통 글자로 그린다
    private static final Pattern URL = Pattern.compile("^(https?://\\S+?)([.,;:!?)\\]]*)$");

    // 26.3에서 키 번호 체계가 바뀌었다(ConfirmPopup 클래스 주석) — 26.x는 바닐라 상수를 그대로 쓴다.
    //? if >=26.1 {
    /*private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            KEY_KP_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER,
            KEY_UP = com.mojang.blaze3d.platform.InputConstants.KEY_UP,
            KEY_DOWN = com.mojang.blaze3d.platform.InputConstants.KEY_DOWN,
            KEY_PAGE_UP = com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP,
            KEY_PAGE_DOWN = com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN,
            KEY_HOME = com.mojang.blaze3d.platform.InputConstants.KEY_HOME,
            KEY_END = com.mojang.blaze3d.platform.InputConstants.KEY_END;
    *///?} else {
    private static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_UP = 265, KEY_DOWN = 264,
            KEY_PAGE_UP = 266, KEY_PAGE_DOWN = 267, KEY_HOME = 268, KEY_END = 269;
    //?}

    private enum Kind { META, H2, H3, PARA, BULLET, ORDERED, GAP }

    /** 파일 한 줄(또는 표 한 행)을 읽은 것 — marker 는 목록 앞에 붙는 "·" 나 "1." */
    private record Block(Kind kind, String text, String marker) { }

    private record Seg(String text, boolean bold) { }

    /** 줄을 나눈 뒤의 한 줄 — x 는 본문 열 왼쪽에서, y 는 본문 맨 위에서 잰 값 */
    private record Line(String text, int x, int y, int color, List<Link> links) { }

    /** 줄 안의 링크 — x 는 그 줄 왼쪽에서 잰 값, url 은 화면에 보이는 글자 그대로다 */
    private record Link(int x, int w, String url) { }

    private record Wrapped(String text, List<Link> links) { }

    private record Hit(int x1, int y1, int x2, int y2, Runnable action) {
        boolean contains(double x, double y) {
            return x >= this.x1 && x < this.x2 && y >= this.y1 && y < this.y2;
        }
    }

    private final Screen parent;
    private final boolean fromConsent;
    private final List<Block> blocks;
    private final List<Line> lines = new ArrayList<>();
    private final List<String> chapters = new ArrayList<>();
    private final List<Integer> chapterY = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private int laidOutW = -1, contentH, scrollY, maxScroll, viewH;
    private final RoomWizardScreen.Wheel wheel = new RoomWizardScreen.Wheel();

    /** @param fromConsent 동의 창에서 열었으면 true — 아래 버튼이 [돌아가기]가 된다 */
    public TermsScreen(Screen parent, boolean fromConsent) {
        //? if >=26.1 {
        /*super(Component.translatable("instant-p2p.terms.title"));
        *///?} else {
        super(Text.translatable("instant-p2p.terms.title"));
        //?}
        this.parent = parent;
        this.fromConsent = fromConsent;
        this.blocks = load();
    }

    /** 다른 화면이 버전 걱정 없이 여는 입구 — [완료]/[돌아가기]·Esc 는 parent 로 돌아간다(parent 의 상태는 그대로다). */
    public static void open(Screen parent, boolean fromConsent) {
        SafetyWarningScreen.open(new TermsScreen(parent, fromConsent));
    }

    private void back() {
        SafetyWarningScreen.open(this.parent);
    }

    // ======================= 본문 읽기(버전 공통) =======================

    private static List<Block> load() {
        String code = tr("instant-p2p.terms.file");
        List<String> tries = new ArrayList<>();
        if (FILE_CODE.matcher(code).matches()) tries.add(code); // 리소스 팩이 키를 덮어써도 terms 폴더 밖으로는 못 나가게
        tries.add("en_us");
        for (String c : tries) {
            try (InputStream in = TermsScreen.class.getResourceAsStream("/assets/instant-p2p/terms/" + c + ".txt")) {
                if (in != null) return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                LOG.warn("[terms] 약관 파일({})을 읽지 못했다: {}", c, e.toString());
            }
        }
        LOG.warn("[terms] 모드 안에 약관 파일이 없다(언어 {})", code);
        return List.of(new Block(Kind.PARA, tr("instant-p2p.terms.load_failed"), ""));
    }

    private static List<Block> parse(String src) {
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

    private static List<Seg> inline(String s) {
        List<Seg> out = new ArrayList<>();
        String[] parts = s.split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) if (!parts[i].isEmpty()) out.add(new Seg(parts[i], i % 2 == 1));
        return out;
    }

    // ======================= 줄 나누기(버전 공통) =======================

    // 본문 열 폭이 바뀔 때(창 크기·GUI 배율)만 다시 나눈다.
    private void layout(int colW) {
        if (colW == this.laidOutW) return;
        this.laidOutW = colW;
        this.lines.clear();
        this.chapters.clear();
        this.chapterY.clear();
        int bulletIndent = this.textW("· "), orderedIndent = this.textW("00. ");
        int y = 0;
        for (int i = 0; i < this.blocks.size(); i++) {
            Block b = this.blocks.get(i);
            switch (b.kind()) {
                case GAP -> y += 4;
                case H2 -> {
                    if (i > 0) y += 8;
                    this.chapters.add(b.text().replace("**", ""));
                    this.chapterY.add(y);
                    y = this.put(this.wrap(inline(b.text()), colW, BOLD), 0, y, C_YELLOW) + 4;
                }
                case H3 -> y = this.put(this.wrap(inline(b.text()), colW, BOLD), 0, y + 4, C_FG) + 3;
                case META -> y = this.put(this.wrap(inline(b.text()), colW, null), 0, y, C_MUTED);
                case PARA -> y = this.put(this.wrap(inline(b.text()), colW, null), 0, y, C_LABEL) + 1;
                case BULLET, ORDERED -> {
                    int indent = b.kind() == Kind.ORDERED ? orderedIndent : bulletIndent;
                    this.lines.add(new Line(b.marker(), 0, y, C_LABEL, List.of()));
                    y = this.put(this.wrap(inline(b.text()), colW - indent, null), indent, y, C_LABEL) + 2;
                }
            }
        }
        this.contentH = y;
    }

    private int put(List<Wrapped> wrapped, int x, int y, int color) {
        for (Wrapped s : wrapped) {
            this.lines.add(new Line(s.text(), x, y, color, s.links()));
            y += LINE_H;
        }
        return y;
    }

    // 띄어쓰기 단위로 줄을 나누고, 한 줄보다 긴 낱말은 글자 단위로 끊는다. 굵게는 낱말마다 서식 코드를 붙여 줄이 바뀌어도 이어진다.
    // forced 가 있으면(장·절 제목) 모든 낱말에 그 서식을 붙인다. 링크 낱말은 하늘색 밑줄로 그리고 줄 안 자리를 적어 둔다(누를 자리).
    // 링크는 글자 단위로 끊지 않는다 — 누를 자리가 두 줄로 갈리지 않게.
    private List<Wrapped> wrap(List<Seg> segs, int maxW, String forced) {
        List<Wrapped> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        List<Link> links = new ArrayList<>();
        int lineW = 0, spaceW = this.textW(" ");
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
                int w = this.textW(shown);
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
                    links.add(new Link(lineW + sep, this.textW(LINK + url.group(1) + RESET), url.group(1)));
                } else {
                    String rest = word;
                    while (line.length() == 0 && rest.length() > 1 && this.textW(pre + rest + post) > maxW) {
                        int n = 1;
                        while (n < rest.length() - 1 && this.textW(pre + rest.substring(0, n + 1) + post) <= maxW) n++;
                        out.add(new Wrapped(pre + rest.substring(0, n) + post, List.of()));
                        rest = rest.substring(n);
                    }
                    shown = pre + rest + post;
                    w = this.textW(shown);
                }
                if (sep > 0) line.append(' ');
                line.append(shown);
                lineW += sep + w;
            }
        }
        if (line.length() > 0 || out.isEmpty()) out.add(new Wrapped(line.toString(), List.copyOf(links)));
        return out;
    }

    private String ellipsis(String s, int w) {
        if (this.textW(s) <= w) return s;
        return this.trimTo(s, w - this.textW("…")) + "…";
    }

    // ======================= 그리기·입력(버전 공통) =======================

    private void drawAll(RoomWizardScreen.Gfx g, int mx, int my) {
        this.hits.clear();
        int top = HEAD_H, bottom = this.height - FOOT_H, sbW = RoomListScreen.SCROLLBAR_W;
        int avail = this.width - 2 * SIDE - SB_GAP - sbW;
        boolean toc = avail - TOC_W - TOC_GAP >= MIN_COL_W;
        int colW = Math.max(40, Math.min(MAX_COL_W, avail - (toc ? TOC_W + TOC_GAP : 0)));
        int groupW = (toc ? TOC_W + TOC_GAP : 0) + colW + SB_GAP + sbW;
        int gx = (this.width - groupW) / 2, docX = gx + (toc ? TOC_W + TOC_GAP : 0);
        this.layout(colW);
        this.viewH = bottom - top;
        int fullH = PAD_TOP + this.contentH + PAD_BOTTOM;
        this.maxScroll = Math.max(0, fullH - this.viewH);
        this.scrollY = Math.max(0, Math.min(this.scrollY, this.maxScroll));

        // 본문 — 바닐라 목록 배경과 위아래 구분선. 넘치는 줄은 잘라 그린다.
        g.menuList(0, top, this.width, bottom, this.scrollY);
        g.scissor(0, top, this.width, bottom);
        int base = top + PAD_TOP - this.scrollY;
        for (Line l : this.lines) {
            int y = base + l.y();
            if (y + LINE_H <= top || y >= bottom) continue;
            int lx = docX + l.x();
            g.text(l.text(), lx, y, l.color());
            // 링크 — 가리키면 흰색으로 덮어 그리고, 다 보이는 줄만 누를 수 있다
            if (y < top || y + 9 > bottom) continue;
            for (Link k : l.links()) {
                int kx = lx + k.x();
                if (mx >= kx && mx < kx + k.w() && my >= y - 1 && my < y + 10) g.text(LINK_HOVER + k.url(), kx, y, C_FG);
                this.hits.add(new Hit(kx, y - 1, kx + k.w(), y + 10, () -> this.openLink(k.url())));
            }
        }
        g.unscissor();
        if (this.maxScroll > 0) {
            int thumb = Math.max(32, this.viewH * this.viewH / fullH); // 바닐라 목록과 같은 최소 32
            int ty = top + (this.viewH - thumb) * this.scrollY / this.maxScroll;
            int sx = docX + colW + SB_GAP;
            g.sprite("widget/scroller_background", sx, top, sbW, this.viewH);
            g.sprite("widget/scroller", sx, ty, sbW, thumb);
        }

        // 목차 — 지금 읽는 장은 노랑, 가리킨 장은 흰색. 누르면 그 장으로 간다.
        if (toc) {
            int cur = 0;
            for (int i = 0; i < this.chapterY.size(); i++) if (this.chapterY.get(i) <= this.scrollY + 2) cur = i;
            if (this.maxScroll > 0 && this.scrollY >= this.maxScroll) cur = this.chapters.size() - 1; // 끝까지 내리면 마지막 장
            for (int i = 0; i < this.chapters.size(); i++) {
                int ty = top + 7 + i * TOC_ROW;
                if (ty + 9 > bottom) break;
                boolean hover = mx >= gx && mx < gx + TOC_W && my >= ty - 2 && my < ty - 2 + TOC_ROW;
                g.text(this.ellipsis(this.chapters.get(i), TOC_W), gx, ty, i == cur ? C_YELLOW : hover ? C_FG : C_MUTED);
                int target = this.chapterY.get(i);
                this.hits.add(new Hit(gx, ty - 2, gx + TOC_W, ty - 2 + TOC_ROW, () -> this.scrollY = target));
            }
        }

        String title = tr("instant-p2p.terms.title");
        g.text(title, (this.width - this.textW(title)) / 2, (HEAD_H - 9) / 2, C_FG);

        // 꼬리 — 버튼 하나(동의 창에서 열었으면 [돌아가기], 아니면 바닐라 [완료])
        String label = tr(this.fromConsent ? "instant-p2p.terms.back" : "gui.done");
        int bx = (this.width - BTN_W) / 2, by = this.height - FOOT_H + (FOOT_H - BTN_H) / 2 + 1;
        boolean hover = mx >= bx && mx < bx + BTN_W && my >= by && my < by + BTN_H;
        g.sprite(hover ? "widget/button_highlighted" : "widget/button", bx, by, BTN_W, BTN_H);
        g.text(label, bx + (BTN_W - this.textW(label)) / 2, by + (BTN_H - 8) / 2, C_FG);
        this.hits.add(new Hit(bx, by, bx + BTN_W, by + BTN_H, this::back));
    }

    private boolean handleKey(int key) {
        if (key == KEY_ENTER || key == KEY_KP_ENTER) {
            this.back();
            return true;
        }
        int page = Math.max(LINE_H, this.viewH - LINE_H * 3);
        if (key == KEY_DOWN) return this.scrollBy(LINE_H * 2);
        if (key == KEY_UP) return this.scrollBy(-LINE_H * 2);
        if (key == KEY_PAGE_DOWN) return this.scrollBy(page);
        if (key == KEY_PAGE_UP) return this.scrollBy(-page);
        if (key == KEY_HOME) return this.scrollBy(-this.scrollY);
        if (key == KEY_END) return this.scrollBy(this.maxScroll);
        return false;
    }

    private boolean scrollBy(int dy) {
        this.scrollY = Math.max(0, Math.min(this.maxScroll, this.scrollY + dy));
        return true;
    }

    private boolean handleClick(double x, double y) {
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit h = this.hits.get(i);
            if (!h.contains(x, y)) continue;
            RoomListScreen.playClick();
            h.action().run();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.maxScroll > 0) return this.scrollBy(-this.wheel.pixels(verticalAmount * LINE_H * 3));
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    // ======================= 버전별 =======================

    //? if >=26.1 {
    /*private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    private int textW(String s) {
        return this.font.width(s);
    }

    private String trimTo(String s, int w) {
        return this.font.plainSubstrByWidth(s, Math.max(0, w));
    }

    // 바닐라 링크 확인 창(열기·복사·취소) — 닫으면 이 화면으로 돌아온다. 26.x 는 confirmLinkNow(URI)
    private void openLink(String url) {
        try {
            net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(url));
        } catch (IllegalArgumentException e) {
            LOG.warn("[terms] 링크를 열지 못했다({}): {}", url, e.toString());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
        this.drawAll(new RoomWizardScreen.Gfx(context, this.font, Objects.requireNonNull(this.minecraft).level != null), mouseX, mouseY);
    }

    @Override
    public void onClose() {
        this.back();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        return this.handleKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubleClick) {
        if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && this.handleClick(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubleClick);
    }
    *///?} else {
    private static String tr(String key) {
        return Text.translatable(key).getString();
    }

    private int textW(String s) {
        return this.textRenderer.getWidth(s);
    }

    private String trimTo(String s, int w) {
        return this.textRenderer.trimToWidth(s, Math.max(0, w));
    }

    // 바닐라 링크 확인 창(열기·복사·취소) — 닫으면 이 화면으로 돌아온다. 1.21~1.21.11 은 open(URI)
    private void openLink(String url) {
        try {
            net.minecraft.client.gui.screen.ConfirmLinkScreen.open(this, java.net.URI.create(url));
        } catch (IllegalArgumentException e) {
            LOG.warn("[terms] 링크를 열지 못했다({}): {}", url, e.toString());
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        this.drawAll(new RoomWizardScreen.Gfx(context, this.textRenderer, Objects.requireNonNull(this.client).world != null), mouseX, mouseY);
    }

    @Override
    public void close() {
        this.back();
    }
    //?}

    // 키·마우스 콜백 시그니처가 버전마다 달라 RoomWizardScreen 과 같은 3분기 — 판정은 handleKey/handleClick 이 한다(26.x 는 위 분기에 있다).
    //? if >=1.21.9 <26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        return this.handleKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubleClick) {
        if (click.button() == 0 && this.handleClick(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubleClick);
    }
    *///?}
    //? if <1.21.9 {
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.handleKey(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.handleClick(mouseX, mouseY)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }
    //?}
}
