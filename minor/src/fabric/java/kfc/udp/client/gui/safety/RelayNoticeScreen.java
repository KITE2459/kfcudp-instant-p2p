package kfc.udp.client.gui.safety;
import kfc.udp.client.gui.GuiDraw;

import kfc.udp.client.gui.room.RoomListScreen;

//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
//?}

import kfc.udp.core.signaling.MojangAuth;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.room.Roles;

import java.util.Objects;
import java.util.UUID;

/**
 * 중계 통신 강제 안내 팝업(회의 결정 D2) — 방송인(streamer) 계정이 방에 <b>접속하거나 방을 열 때마다</b> 띄운다.
 * <p>
 * 켜져 있으면 "IP 가 가려지고 있다, 끄면 드러날 수 있다"를, 꺼져 있으면 "IP 가 드러날 수 있다"는 경고와 [켜고 계속하기]를 보여 준다.
 * 강제가 아니다 — 끄고 켜는 것은 본인이 정한다. 아래의 큰 "다시 보지 않기"는 지금 상태 그대로 계속하면서 이 계정에서는 다시 띄우지
 * 않는다(P2PConfig.hideRelayNotice, 이 PC 에만 계정별로 저장). Esc 는 접속·방 열기를 그만둔다.
 * <p>
 * 그리기와 입력은 SafetyWarningScreen 과 같은 방식(위젯 없이 손으로 그리고 클릭 판정도 직접)이다.
 */
public class RelayNoticeScreen extends Screen {

    private static final int PAD = 10, LINE_H = 12, GAP = 10;
    private static final int BTN_W = 110, BTN_H = 20, BTN_GAP = 8;
    private static final int BIG_W = 2 * BTN_W + BTN_GAP, BIG_H = 26;
    private static final int DIM_COLOR = 0xC0000000, TEXT_COLOR = 0xFFFFFFFF;
    private static final int ON_ACCENT = 0xFF55FFFF, ON_BG = 0xFF0B2626;
    private static final int OFF_ACCENT = 0xFFFFFF55, OFF_BG = 0xFF2A2A0B;
    //? if >=26.1 {
    /*private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            KEY_KP_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER,
            KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
    *///?} else {
    private static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_ESCAPE = 256;
    //?}

    /**
     * 팝업을 거쳐 다시 들어온 호출(접속·방 열기)은 막지 않는다 — {@link #gate} 가 띄운 팝업에서 계속하기를 누르면 같은 호출을 한 번 더
     * 부르는데, 그 호출이 이 값을 보고 그냥 지나간다. 클라이언트 스레드에서만 읽고 쓴다.
     */
    private static boolean passing;

    private final Screen parent;
    private final String accountUuid;
    private final Runnable proceed;
    private final boolean relayOn;
    private final String heading;
    private final String[] lines;

    // render()에서 매 프레임 다시 계산해 기록해 두는 클릭 판정 좌표 — 그리기 전이면 -1이라 안 맞는다.
    private int primaryX = -1, secondaryX = -1, btnY = -1, bigX = -1, bigY = -1;

    /**
     * 방송인이면서 이 계정에서 "다시 보지 않기"를 누르지 않았으면 팝업을 띄우고 true 를 돌려준다 — 호출부는 하던 일을 멈춘다.
     * 사용자가 계속하기를 고르면 {@code proceed} 가 같은 일을 다시 부르고, 그때는 false 라 그대로 진행된다.
     * 역할 목록(Roles)을 아직 못 받았으면 방송인으로 보지 않는다(팝업 없이 진행).
     */
    public static boolean gate(Screen parent, Runnable proceed) {
        if (passing) return false;
        String me = MojangAuth.currentUuidOrNull();
        if (me == null || P2PConfig.isRelayNoticeHidden(me) || !Roles.isStreamer(UUID.fromString(me))) return false;
        SafetyWarningScreen.open(new RelayNoticeScreen(parent, me, proceed));
        return true;
    }

    private RelayNoticeScreen(Screen parent, String accountUuid, Runnable proceed) {
        //? if >=26.1 {
        /*super(Component.translatable("instant-p2p.relay_notice.on.title"));
        *///?} else {
        super(Text.translatable("instant-p2p.relay_notice.on.title"));
        //?}
        this.parent = parent;
        this.accountUuid = accountUuid;
        this.proceed = proceed;
        this.relayOn = P2PConfig.isRelayOnly();
        String state = this.relayOn ? "on" : "off";
        this.heading = tr("instant-p2p.relay_notice." + state + ".title");
        this.lines = tr("instant-p2p.relay_notice." + state + ".body").split("\n");
    }

    private static String tr(String key) {
        //? if >=26.1 {
        /*return Component.translatable(key).getString();
        *///?} else {
        return Text.translatable(key).getString();
        //?}
    }

    private String primaryLabel() {
        return tr(this.relayOn ? "instant-p2p.relay_notice.continue" : "instant-p2p.relay_notice.turn_on");
    }

    private String secondaryLabel() {
        return tr(this.relayOn ? "gui.cancel" : "instant-p2p.relay_notice.keep_off");
    }

    private void onPrimary() {
        if (!this.relayOn) P2PConfig.setRelayOnly(true);
        this.continueAction();
    }

    private void onSecondary() {
        if (this.relayOn) this.backToParent();
        else this.continueAction();
    }

    private void onDontShowAgain() {
        P2PConfig.hideRelayNotice(this.accountUuid);
        this.continueAction();
    }

    // 부모 화면으로 먼저 돌아간 뒤에 진행한다 — 접속은 ConnectScreen 이, 방 열기는 그 경로가 화면을 직접 바꾸므로(SafetyWarningScreen 과 같다).
    private void continueAction() {
        this.backToParent();
        passing = true;
        try {
            this.proceed.run();
        } finally {
            passing = false;
        }
    }

    private void backToParent() {
        //? if >=26.1 {
        /*Objects.requireNonNull(this.minecraft).setScreenAndShow(this.parent);
        *///?} else {
        Objects.requireNonNull(this.client).setScreen(this.parent);
        //?}
    }

    private boolean hit(int bx, int by, int bw, int bh, double mouseX, double mouseY) {
        return bx >= 0 && mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
    }

    private void handleClick(double mouseX, double mouseY) {
        if (this.hit(this.bigX, this.bigY, BIG_W, BIG_H, mouseX, mouseY)) {
            GuiDraw.playClick();
            this.onDontShowAgain();
        } else if (this.hit(this.primaryX, this.btnY, BTN_W, BTN_H, mouseX, mouseY)) {
            GuiDraw.playClick();
            this.onPrimary();
        } else if (this.hit(this.secondaryX, this.btnY, BTN_W, BTN_H, mouseX, mouseY)) {
            GuiDraw.playClick();
            this.onSecondary();
        }
    }

    private boolean handleKey(int keyCode) {
        if (keyCode == KEY_ENTER || keyCode == KEY_KP_ENTER) { this.onPrimary(); return true; }
        if (keyCode == KEY_ESCAPE) { this.backToParent(); return true; }
        return false;
    }

    /** 패널 크기·좌표 — 세 버전 분기의 render 가 같은 값을 쓴다. 반환: {panelX, panelY, panelW, panelH}. */
    private int[] layout(java.util.List<String> wrapped, int headingW, java.util.function.ToIntFunction<String> width) {
        int contentW = Math.max(headingW * 2, BIG_W);
        for (String line : wrapped) contentW = Math.max(contentW, width.applyAsInt(line));
        int panelW = contentW + 2 * PAD;
        int panelH = PAD + LINE_H * 2 + GAP + wrapped.size() * LINE_H + GAP + BTN_H + GAP + BIG_H + PAD;
        int px = this.width / 2 - panelW / 2, py = (this.height - panelH) / 2;
        int cx = this.width / 2;
        this.btnY = py + PAD + LINE_H * 2 + GAP + wrapped.size() * LINE_H + GAP;
        this.primaryX = cx - BTN_GAP / 2 - BTN_W;
        this.secondaryX = cx + BTN_GAP / 2;
        this.bigX = cx - BIG_W / 2;
        this.bigY = this.btnY + BTN_H + GAP;
        return new int[] {px, py, panelW, panelH};
    }

    private static java.util.List<String> wrap(String[] src, int maxW, java.util.function.ToIntFunction<String> width) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String line : src) {
            StringBuilder cur = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                cur.append(line.charAt(i));
                if (width.applyAsInt(cur.toString()) > maxW && cur.length() > 1) {
                    cur.setLength(cur.length() - 1);
                    out.add(cur.toString());
                    cur.setLength(0);
                    i--;
                }
            }
            out.add(cur.toString());
        }
        return out;
    }

    private int accent() {
        return this.relayOn ? ON_ACCENT : OFF_ACCENT;
    }

    private int bg() {
        return this.relayOn ? ON_BG : OFF_BG;
    }

    // ---- 입력 (마우스·키 콜백 시그니처가 버전마다 달라 SafetyWarningScreen 과 같은 3분기) ----

    //? if >=26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        return this.handleKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubleClick) {
        if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) this.handleClick(click.x(), click.y());
        return true;
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        return this.handleKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubleClick) {
        if (click.button() == 0) this.handleClick(click.x(), click.y());
        return true;
    }
    *///?}
    //? if <1.21.9 {
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.handleKey(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) this.handleClick(mouseX, mouseY);
        return true;
    }
    //?}

    // ---- 렌더 ----

    //? if >=26.1 {
    /*
    //? if >=26.4 {
    /^@Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX(), mouseY = context.mouseY();
        float deltaTicks = context.partialTicks();
    ^///?} else {
    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
    //?}
        //? if >=26.4 {
        /^super.extractRenderState(context);
        ^///?} else {
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
        //?}
        Font font = this.font;
        int cx = this.width / 2;
        java.util.List<String> lines = wrap(this.lines, this.width - 2 * PAD - 24, font::width);
        int[] p = this.layout(lines, font.width(this.heading), font::width);
        int px = p[0], py = p[1], panelW = p[2], panelH = p[3];

        context.fill(0, 0, this.width, this.height, DIM_COLOR);
        context.fill(px, py, px + panelW, py + panelH, this.accent());
        context.fill(px + 1, py + 1, px + panelW - 1, py + panelH - 1, this.bg());

        int headingY = py + PAD;
        context.pose().pushMatrix();
        context.pose().scale(2f, 2f);
        context.centeredText(font, Component.literal(this.heading), cx / 2, headingY / 2, this.accent());
        context.pose().popMatrix();

        int y = headingY + LINE_H * 2 + GAP;
        for (String line : lines) {
            context.centeredText(font, Component.literal(line), cx, y, TEXT_COLOR);
            y += LINE_H;
        }

        this.button(context, font, this.primaryX, this.btnY, BTN_W, BTN_H, this.primaryLabel(), mouseX, mouseY);
        this.button(context, font, this.secondaryX, this.btnY, BTN_W, BTN_H, this.secondaryLabel(), mouseX, mouseY);
        this.button(context, font, this.bigX, this.bigY, BIG_W, BIG_H, tr("instant-p2p.relay_notice.dont_show_again"), mouseX, mouseY);
    }

    private void button(GuiGraphicsExtractor context, Font font, int bx, int by, int bw, int bh, String label, int mouseX, int mouseY) {
        GuiDraw.drawSprite(context, this.hit(bx, by, bw, bh, mouseX, mouseY) ? "widget/button_highlighted" : "widget/button", bx, by, bw, bh);
        context.text(font, label, bx + (bw - font.width(label)) / 2, by + (bh - 8) / 2, TEXT_COLOR);
    }

    @Override
    public void onClose() {
        this.backToParent();
    }
    *///?} else {
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        TextRenderer font = this.textRenderer;
        int cx = this.width / 2;
        java.util.List<String> lines = wrap(this.lines, this.width - 2 * PAD - 24, font::getWidth);
        int[] p = this.layout(lines, font.getWidth(this.heading), font::getWidth);
        int px = p[0], py = p[1], panelW = p[2], panelH = p[3];

        //? if >=1.21.6 {
        /*context.createNewRootLayer();
        *///?} else {
        context.draw();
        context.getMatrices().push();
        context.getMatrices().translate(0f, 0f, 400f);
        //?}
        context.fill(0, 0, this.width, this.height, DIM_COLOR);
        context.fill(px, py, px + panelW, py + panelH, this.accent());
        context.fill(px + 1, py + 1, px + panelW - 1, py + panelH - 1, this.bg());

        int headingY = py + PAD;
        //? if >=1.21.6 {
        /*context.getMatrices().pushMatrix();
        context.getMatrices().scale(2f, 2f);
        *///?} else {
        context.getMatrices().push();
        context.getMatrices().scale(2f, 2f, 1f);
        //?}
        context.drawCenteredTextWithShadow(font, Text.literal(this.heading), cx / 2, headingY / 2, this.accent());
        //? if >=1.21.6 {
        /*context.getMatrices().popMatrix();
        *///?} else {
        context.getMatrices().pop();
        //?}

        int y = headingY + LINE_H * 2 + GAP;
        for (String line : lines) {
            context.drawCenteredTextWithShadow(font, Text.literal(line), cx, y, TEXT_COLOR);
            y += LINE_H;
        }

        this.button(context, font, this.primaryX, this.btnY, BTN_W, BTN_H, this.primaryLabel(), mouseX, mouseY);
        this.button(context, font, this.secondaryX, this.btnY, BTN_W, BTN_H, this.secondaryLabel(), mouseX, mouseY);
        this.button(context, font, this.bigX, this.bigY, BIG_W, BIG_H, tr("instant-p2p.relay_notice.dont_show_again"), mouseX, mouseY);
        //? if <1.21.6 {
        context.getMatrices().pop();
        //?}
    }

    private void button(DrawContext context, TextRenderer font, int bx, int by, int bw, int bh, String label, int mouseX, int mouseY) {
        GuiDraw.drawSprite(context, this.hit(bx, by, bw, bh, mouseX, mouseY) ? "widget/button_highlighted" : "widget/button", bx, by, bw, bh);
        context.drawTextWithShadow(font, label, bx + (bw - font.getWidth(label)) / 2, by + (bh - 8) / 2, TEXT_COLOR);
    }

    @Override
    public void close() {
        this.backToParent();
    }
    //?}
}
