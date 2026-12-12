package kfc.udp.client.gui;

import kfc.udp.client.gui.room.MultiplayerTabs;
import kfc.udp.client.gui.room.RoomListScreen;
import kfc.udp.client.gui.room.RoomWizardScreen;
import kfc.udp.client.gui.safety.SafetyWarningScreen;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import kfc.udp.core.ui.DocLayout;
import kfc.udp.core.ui.DocLayout.Block;
import kfc.udp.core.ui.DocLayout.Line;
import kfc.udp.core.ui.DocLayout.Link;
import kfc.udp.core.ui.TextMeasure;

/**
 * 긴 글을 읽는 화면의 바탕 — 약관 화면(TermsScreen)과 릴리스 노트 화면(ReleaseNotesScreen)이 같이 쓴다.
 * 생김새는 꼴드가 고른 "약관 화면 시안 v1"(2026-11-15)을 따른다: 바닐라 목록 화면처럼 위에 제목, 가운데 스크롤 본문과 왼쪽 목차 칸,
 * 아래 버튼 줄(하위 화면이 {@link #buttons()} 로 정한다). 좁은 창에서는 목차 칸을 접는다. 제목 아래에는 한 줄 상태({@link #status()})를 띄울 수 있다.
 * <p>
 * 본문은 마크다운 일부만 쓴다: "## " 장(목차에 실린다), "### " 절, "- " 목록, "1. " 번호 목록, "| a | b |" 표, "> " 머리말, **굵게**.
 * https:// 로 시작하는 낱말은 링크다(띄어쓰기로 떨어진 낱말로 쓴다) — 누르면 바닐라 링크 확인 창(열기·복사)이 뜬다.
 * <p>
 * 그리기는 {@link RoomWizardScreen}의 그리기 어댑터(Gfx)를 같이 쓰고, 클릭은 그 화면처럼 직전 프레임에 그린 자리로 판정한다. 굵게는 마크
 * 서식 코드(§l)로 그린다 — 글자 폭 계산(font.width)도 서식 코드를 알아서 처리한다.
 */
public abstract class DocScreen extends Screen {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-doc");

    // ---- 배치(마크 GUI 픽셀) — 머리·꼬리는 바닐라 목록 화면(HeaderAndFooterLayout)과 같은 33, 본문 열은 최대 300, 목차 칸 104 ----
    private static final int HEAD_H = 33, FOOT_H = 33, PAD_TOP = 6, PAD_BOTTOM = 10, SIDE = 20;
    private static final int TOC_W = 104, TOC_GAP = 12, TOC_ROW = 12, MAX_COL_W = 300, MIN_COL_W = 220, SB_GAP = 4;
    private static final int LINE_H = DocLayout.LINE_H, BTN_W = 200, BTN_W_MANY = 150, BTN_GAP = 8, BTN_H = 20;

    private static final int C_FG = DocLayout.C_FG, C_MUTED = DocLayout.C_MUTED, C_YELLOW = DocLayout.C_YELLOW;
    private static final String LINK = "§b§n", LINK_HOVER = "§f§n", RESET = "§r";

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

    /** 아래 버튼 하나 — active 가 false 면 회색으로 그리고 눌리지 않는다(진행 중 표시 등). */
    public record Btn(String label, boolean active, Runnable action) { }

    private record Hit(int x1, int y1, int x2, int y2, Runnable action) {
        boolean contains(double x, double y) {
            return x >= this.x1 && x < this.x2 && y >= this.y1 && y < this.y2;
        }
    }

    private final Screen parent;
    private final String titleKey;
    private final List<Block> blocks;
    private final List<Line> lines = new ArrayList<>();
    private final List<String> chapters = new ArrayList<>();
    private final List<Integer> chapterY = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private int laidOutW = -1, contentH, scrollY, maxScroll, viewH;
    private final RoomWizardScreen.Wheel wheel = new RoomWizardScreen.Wheel();

    /** @param markdown 본문(위 형식). 첫 줄이 "# " 이면 문서 제목으로 보고 건너뛴다 — 화면 제목(titleKey)이 대신한다. */
    protected DocScreen(String titleKey, Screen parent, String markdown) {
        //? if >=26.1 {
        /*super(Component.translatable(titleKey));
        *///?} else {
        super(Text.translatable(titleKey));
        //?}
        this.parent = parent;
        this.titleKey = titleKey;
        this.blocks = DocLayout.parse(markdown);
    }

    /** 아래 버튼 줄 — 매 프레임 부르므로 상태가 바뀌면 다음 프레임에 바로 반영된다. */
    protected abstract List<Btn> buttons();

    /** 머리의 탭 줄(두 개) — 있으면 제목 대신 멀티플레이 화면과 같은 탭을 그린다. active 가 false 인 탭이 지금 보는 탭이다(눌리지 않는다). */
    protected List<Btn> tabs() {
        return List.of();
    }

    /** 제목 아래 한 줄(진행 상황·오류). 없으면 빈 문자열. */
    protected String status() {
        return "";
    }

    /** Esc·[완료] 등 — parent 로 돌아간다(parent 의 상태는 그대로다). */
    protected void back() {
        SafetyWarningScreen.open(this.parent);
    }

    /** Enter 키 — 기본은 돌아가기. */
    protected void enter() {
        this.back();
    }

    // ======================= 줄 나누기 — core.ui.DocLayout =======================

    private final TextMeasure measure = new kfc.udp.core.ui.TextMeasure() {
        @Override public int width(String s) { return DocScreen.this.textW(s); }
        @Override public String trim(String s, int w) { return DocScreen.this.trimTo(s, w); }
    };

    // 본문 열 폭이 바뀔 때(창 크기·GUI 배율)만 다시 나눈다.
    private void layout(int colW) {
        if (colW == this.laidOutW) return;
        this.laidOutW = colW;
        DocLayout.Result r = DocLayout.layout(this.blocks, colW, this.measure);
        this.lines.clear();
        this.lines.addAll(r.lines());
        this.chapters.clear();
        this.chapters.addAll(r.chapters());
        this.chapterY.clear();
        this.chapterY.addAll(r.chapterY());
        this.contentH = r.height();
    }

    private String ellipsis(String s, int w) {
        return this.measure.ellipsis(s, w);
    }

    // ======================= 그리기·입력(버전 공통) =======================

    private void drawAll(Gfx g, int mx, int my) {
        this.hits.clear();
        List<Btn> tabs = this.tabs();
        int top = tabs.isEmpty() ? HEAD_H : MultiplayerTabs.BOTTOM, bottom = this.height - FOOT_H, sbW = RoomListScreen.SCROLLBAR_W;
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

        // 머리 — 제목, 상태 줄이 있으면 제목을 올리고 그 아래에 노랗게
        String title = tr(this.titleKey);
        String status = this.status();
        if (!tabs.isEmpty()) {
            // 탭 줄이 제목 자리 — 그림은 drawTabs(멀티플레이 화면의 탭과 같은 것), 여기서는 누를 자리만
            for (int i = 0; i < tabs.size(); i++) {
                Btn t = tabs.get(i);
                int tx = MultiplayerTabs.tabX(this.width, i), tw = MultiplayerTabs.tabWidth(this.width);
                if (t.active()) this.hits.add(new Hit(tx, MultiplayerTabs.TAB_Y, tx + tw, MultiplayerTabs.BOTTOM, t.action()));
            }
        } else if (status.isEmpty()) {
            g.text(title, (this.width - this.textW(title)) / 2, (HEAD_H - 9) / 2, C_FG);
        } else {
            g.text(title, (this.width - this.textW(title)) / 2, 6, C_FG);
            String s = this.ellipsis(status, this.width - 2 * SIDE);
            g.text(s, (this.width - this.textW(s)) / 2, 18, C_YELLOW);
        }

        // 꼬리 — 버튼 줄(하나면 넓게, 여럿이면 나란히 가운데)
        List<Btn> buttons = this.buttons();
        int bw = buttons.size() == 1 ? BTN_W : BTN_W_MANY;
        int bx = (this.width - (buttons.size() * bw + (buttons.size() - 1) * BTN_GAP)) / 2;
        int by = this.height - FOOT_H + (FOOT_H - BTN_H) / 2 + 1;
        for (Btn b : buttons) {
            boolean hover = b.active() && mx >= bx && mx < bx + bw && my >= by && my < by + BTN_H;
            g.sprite(!b.active() ? "widget/button_disabled" : hover ? "widget/button_highlighted" : "widget/button", bx, by, bw, BTN_H);
            String label = this.ellipsis(b.label(), bw - 8);
            g.text(label, bx + (bw - this.textW(label)) / 2, by + (BTN_H - 8) / 2, b.active() ? C_FG : C_MUTED);
            if (b.active()) this.hits.add(new Hit(bx, by, bx + bw, by + BTN_H, b.action()));
            bx += bw + BTN_GAP;
        }
    }

    private boolean handleKey(int key) {
        if (key == KEY_ENTER || key == KEY_KP_ENTER) {
            this.enter();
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
            GuiDraw.playClick();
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
    /*protected static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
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
            LOG.warn("[doc] 링크를 열지 못했다({}): {}", url, e.toString());
        }
    }

    //? if >=26.4 {
    /^@Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX(), mouseY = context.mouseY();
        float deltaTicks = context.partialTicks();
        super.extractRenderState(context);
    ^///?} else {
    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
    //?}
        this.drawAll(new Gfx(context, this.font, Objects.requireNonNull(this.minecraft).level != null), mouseX, mouseY);
        List<Btn> tabs = this.tabs(); // 본문 위 구분선을 탭이 덮게 마지막에
        if (tabs.size() == 2) MultiplayerTabs.render(context, this.font, this.width, mouseX, mouseY,
                Component.literal(tabs.get(0).label()), Component.literal(tabs.get(1).label()), !tabs.get(0).active());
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
    protected static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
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
            LOG.warn("[doc] 링크를 열지 못했다({}): {}", url, e.toString());
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        this.drawAll(new Gfx(context, this.textRenderer, Objects.requireNonNull(this.client).world != null), mouseX, mouseY);
        List<Btn> tabs = this.tabs();
        if (tabs.size() == 2) MultiplayerTabs.render(context, this.textRenderer, this.width, mouseX, mouseY,
                Text.literal(tabs.get(0).label()), Text.literal(tabs.get(1).label()), !tabs.get(0).active());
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
