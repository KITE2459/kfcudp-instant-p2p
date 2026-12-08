package kfc.udp.client.gui.room;

import kfc.udp.client.gui.OfficialDiscordButton;
import kfc.udp.core.streamer.DiscordLink;
//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
//?}

/**
 * 디스코드 연동 화면 — 방 목록 아래 줄의 디스코드 버튼, 그리고 "디스코드 인증자만" 방에 미인증 상태로 들어가려 할 때 연다.
 * 순서: [공식 디스코드 열기] → [코드 받기] → 인증 채널 패널의 [마인크래프트 연동](warden 봇) → 뜬 창에 코드 입력 → 여기서 [새로고침].
 * 같은 패널의 [인증하기]는 서버 규칙 동의(커뮤니티 역할)용이라 연동과 무관하고, 이미 동의한 사람은 "이미 인증"만 뜬다 — 안내가 둘을
 * 구분해야 하는 이유.
 * 코드 확인은 디스코드 봇과 서버가 하고(DiscordLink 클래스 주석), 이 화면은 코드 발급·남은 시간·연동 상태만 보여 준다.
 * <p>
 * 코드는 10분짜리 한 번용이라 남은 시간을 매 tick 다시 적고, 만료되면 지운다(다시 받으면 이전 코드는 서버에서 무효).
 * 레이아웃은 ChzzkLinkScreen 과 같다 — 뒤로가기/새로고침은 위 모서리, 설명은 패널 폭에 맞춰 줄바꿈.
 */
public class DiscordLinkScreen extends Screen {

    private static final int PANEL_W = 260;
    private static final int CORNER_BTN_W = 70, CORNER_BTN_H = 20, CORNER_MARGIN = 8;
    private static final int TITLE_Y = 34;
    private static final int DESC_Y = 50;
    private static final int LINE_H = 10;
    private static final int CODE_BTN_W = 140, COPY_BTN_W = 60, CODE_BOX_H = 26;
    private static final int ROW_BTN_W = 120, ROW_GAP = 4; // [공식 디스코드 열기] [코드 받기] 한 줄
    private static final int CODE_COLOR = 0xFFFFAA00, BOX_BG = 0xC0000000, BOX_BORDER = 0xFF5865F2; // 테두리는 디스코드 색

    //? if >=26.1 {
    /*private static final Component TITLE_TEXT = Component.translatable("instant-p2p.discord_link.title");
    private static final Component ROOM_REASON_TEXT = Component.translatable("instant-p2p.discord_link.room_reason").withStyle(ChatFormatting.YELLOW);
    private static final Component[] STEP_TEXTS = {
            Component.translatable("instant-p2p.discord_link.step1").withStyle(ChatFormatting.GRAY),
            Component.translatable("instant-p2p.discord_link.step2").withStyle(ChatFormatting.GRAY),
            Component.translatable("instant-p2p.discord_link.step3").withStyle(ChatFormatting.GRAY),
            Component.translatable("instant-p2p.discord_link.step4").withStyle(ChatFormatting.GRAY)};
    private static final Component OPEN_DISCORD_TEXT = Component.translatable("instant-p2p.discord_link.open_discord");
    private static final Component GET_CODE_TEXT = Component.translatable("instant-p2p.discord_link.get_code");
    private static final Component NEW_CODE_TEXT = Component.translatable("instant-p2p.discord_link.new_code");
    private static final Component COPY_TEXT = Component.translatable("instant-p2p.discord_link.copy");
    private static final Component COPIED_TEXT = Component.translatable("instant-p2p.discord_link.copied");
    private static final Component REFRESH_TEXT = Component.translatable("instant-p2p.discord_link.refresh");
    private static final Component CHECKING_TEXT = Component.translatable("instant-p2p.discord_link.checking").withStyle(ChatFormatting.GRAY);
    private static final Component REQUESTING_TEXT = Component.translatable("instant-p2p.discord_link.requesting").withStyle(ChatFormatting.GRAY);
    *///?} else {
    private static final Text TITLE_TEXT = Text.translatable("instant-p2p.discord_link.title");
    private static final Text ROOM_REASON_TEXT = Text.translatable("instant-p2p.discord_link.room_reason").formatted(Formatting.YELLOW);
    private static final Text[] STEP_TEXTS = {
            Text.translatable("instant-p2p.discord_link.step1").formatted(Formatting.GRAY),
            Text.translatable("instant-p2p.discord_link.step2").formatted(Formatting.GRAY),
            Text.translatable("instant-p2p.discord_link.step3").formatted(Formatting.GRAY),
            Text.translatable("instant-p2p.discord_link.step4").formatted(Formatting.GRAY)};
    private static final Text OPEN_DISCORD_TEXT = Text.translatable("instant-p2p.discord_link.open_discord");
    private static final Text GET_CODE_TEXT = Text.translatable("instant-p2p.discord_link.get_code");
    private static final Text NEW_CODE_TEXT = Text.translatable("instant-p2p.discord_link.new_code");
    private static final Text COPY_TEXT = Text.translatable("instant-p2p.discord_link.copy");
    private static final Text COPIED_TEXT = Text.translatable("instant-p2p.discord_link.copied");
    private static final Text REFRESH_TEXT = Text.translatable("instant-p2p.discord_link.refresh");
    private static final Text CHECKING_TEXT = Text.translatable("instant-p2p.discord_link.checking").formatted(Formatting.GRAY);
    private static final Text REQUESTING_TEXT = Text.translatable("instant-p2p.discord_link.requesting").formatted(Formatting.GRAY);
    //?}

    private final Screen parent;
    /** "디스코드 인증자만" 방에 들어가려다 열렸으면 true — 맨 위에 그 이유를 노란 글씨로 적는다. */
    private final boolean forRoom;
    /** 받은 코드(없으면 null) — 화면을 다시 짜도(창 크기 변경) 남도록 위젯이 아니라 필드에 둔다. */
    private DiscordLink.Code code;
    private int statusY, codeBtnY, codeBoxY, timeY;
    //? if >=26.1 {
    /*private StringWidget statusText;
    private Button codeButton;
    private Button copyButton;
    *///?} else {
    private TextWidget statusText;
    private ButtonWidget codeButton;
    private ButtonWidget copyButton;
    //?}

    public DiscordLinkScreen(Screen parent) {
        this(parent, false);
    }

    public DiscordLinkScreen(Screen parent, boolean forRoom) {
        super(TITLE_TEXT);
        this.parent = parent;
        this.forRoom = forRoom;
    }

    private int panelX() {
        return this.width / 2 - PANEL_W / 2;
    }

    /** 코드 상자 안 코드의 왼쪽 끝 — 복사 버튼이 상자 오른쪽에 붙으므로 둘을 합친 폭을 가운데에 놓는다. */
    private int codeBoxX() {
        return this.width / 2 - (CODE_BTN_W + 4 + COPY_BTN_W) / 2;
    }

    private long remainingSec() {
        return this.code == null ? 0 : Math.max(0, (this.code.expiresAtMs() - System.currentTimeMillis() + 999) / 1000);
    }

    @Override
    public void tick() {
        // 만료되면 코드를 지운다 — 서버도 더는 받지 않는다.
        if (this.code != null && this.remainingSec() == 0) {
            this.code = null;
            this.updateCodeWidgets();
        }
    }

    private void updateCodeWidgets() {
        if (this.codeButton == null) return;
        this.codeButton.setMessage(this.code == null ? GET_CODE_TEXT : NEW_CODE_TEXT);
        kfc.udp.client.gui.WidgetVis.visible(this.copyButton, this.code != null);
        this.copyButton.setMessage(COPY_TEXT);
    }

    //? if >=26.1 {
    /*@Override
    protected void init() {
        int x = this.panelX();
        int y = DESC_Y;
        if (this.forRoom) y += this.font.split(ROOM_REASON_TEXT, PANEL_W).size() * LINE_H + 6;
        this.statusY = y;
        y += 9 + 8;
        for (Component step : STEP_TEXTS) y += this.font.split(step, PANEL_W).size() * LINE_H + 2;
        this.codeBtnY = y + 6;
        this.codeBoxY = this.codeBtnY + 20 + 8;
        this.timeY = this.codeBoxY + CODE_BOX_H + 4;

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> this.onClose())
                .bounds(CORNER_MARGIN, CORNER_MARGIN, CORNER_BTN_W, CORNER_BTN_H).build());
        this.addRenderableWidget(Button.builder(REFRESH_TEXT, b -> this.refreshStatus())
                .bounds(this.width - CORNER_MARGIN - CORNER_BTN_W, CORNER_MARGIN, CORNER_BTN_W, CORNER_BTN_H).build());
        this.statusText = new StringWidget(x, this.statusY, PANEL_W, 9, CHECKING_TEXT, this.font);
        this.addRenderableWidget(this.statusText);
        this.addRenderableWidget(Button.builder(OPEN_DISCORD_TEXT, b -> OfficialDiscordButton.open(this))
                .bounds(this.width / 2 - ROW_GAP / 2 - ROW_BTN_W, this.codeBtnY, ROW_BTN_W, 20).build());
        this.codeButton = Button.builder(GET_CODE_TEXT, b -> this.onGetCode())
                .bounds(this.width / 2 + ROW_GAP / 2, this.codeBtnY, ROW_BTN_W, 20).build();
        this.addRenderableWidget(this.codeButton);
        this.copyButton = Button.builder(COPY_TEXT, b -> this.onCopy())
                .bounds(this.codeBoxX() + CODE_BTN_W + 4, this.codeBoxY + (CODE_BOX_H - 20) / 2, COPY_BTN_W, 20).build();
        this.addRenderableWidget(this.copyButton);
        this.updateCodeWidgets();
        this.refreshStatus();
    }

    @Override
    public void onClose() {
        assert this.minecraft != null;
        this.minecraft.setScreenAndShow(this.parent);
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
        int x = this.panelX();
        context.centeredText(this.font, this.title, this.width / 2, TITLE_Y, 0xFFFFFFFF);
        if (this.forRoom) this.drawWrapped(context, ROOM_REASON_TEXT, x, DESC_Y, 0xFFFFFF55);
        int y = this.statusY + 9 + 8;
        for (Component step : STEP_TEXTS) y = this.drawWrapped(context, step, x, y, 0xFFA0A0A0) + 2;
        if (this.code == null) return;
        int bx = this.codeBoxX();
        context.fill(bx, this.codeBoxY, bx + CODE_BTN_W, this.codeBoxY + CODE_BOX_H, BOX_BG);
        context.outline(bx, this.codeBoxY, CODE_BTN_W, CODE_BOX_H, BOX_BORDER);
        // 코드는 두 배 크기로 — 디스코드 창에 옮겨 칠 글자라 잘 보여야 한다(RelayNoticeScreen 제목과 같은 요령).
        int cx = bx + CODE_BTN_W / 2, cy = this.codeBoxY + (CODE_BOX_H - 16) / 2;
        context.pose().pushMatrix();
        context.pose().scale(2f, 2f);
        context.centeredText(this.font, Component.literal(this.code.code()), cx / 2, cy / 2, CODE_COLOR);
        context.pose().popMatrix();
        long s = this.remainingSec();
        context.centeredText(this.font, Component.translatable("instant-p2p.discord_link.expires_in", s / 60 + ":" + String.format("%02d", s % 60)),
                this.width / 2, this.timeY, 0xFFA0A0A0);
    }

    private int drawWrapped(GuiGraphicsExtractor context, Component text, int x, int y, int color) {
        for (net.minecraft.util.FormattedCharSequence line : this.font.split(text, PANEL_W)) {
            context.text(this.font, line, x, y, color);
            y += LINE_H;
        }
        return y;
    }

    private void onCopy() {
        if (this.code == null) return;
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(this.code.code());
        this.copyButton.setMessage(COPIED_TEXT);
    }

    private void setStatus(String key, ChatFormatting color, Object... args) {
        this.statusText.setMessage(Component.translatable(key, args).withStyle(color));
    }

    private void runOnClientThread(Runnable r) {
        net.minecraft.client.Minecraft.getInstance().execute(r);
    }
    *///?} else {
    @Override
    protected void init() {
        int x = this.panelX();
        int y = DESC_Y;
        if (this.forRoom) y += this.textRenderer.wrapLines(ROOM_REASON_TEXT, PANEL_W).size() * LINE_H + 6;
        this.statusY = y;
        y += 9 + 8;
        for (Text step : STEP_TEXTS) y += this.textRenderer.wrapLines(step, PANEL_W).size() * LINE_H + 2;
        this.codeBtnY = y + 6;
        this.codeBoxY = this.codeBtnY + 20 + 8;
        this.timeY = this.codeBoxY + CODE_BOX_H + 4;

        this.addDrawableChild(ButtonWidget.builder(ScreenTexts.BACK, b -> this.close())
                .dimensions(CORNER_MARGIN, CORNER_MARGIN, CORNER_BTN_W, CORNER_BTN_H).build());
        this.addDrawableChild(ButtonWidget.builder(REFRESH_TEXT, b -> this.refreshStatus())
                .dimensions(this.width - CORNER_MARGIN - CORNER_BTN_W, CORNER_MARGIN, CORNER_BTN_W, CORNER_BTN_H).build());
        this.statusText = new TextWidget(x, this.statusY, PANEL_W, 9, CHECKING_TEXT, this.textRenderer);
        this.addDrawableChild(this.statusText);
        this.addDrawableChild(ButtonWidget.builder(OPEN_DISCORD_TEXT, b -> OfficialDiscordButton.open(this))
                .dimensions(this.width / 2 - ROW_GAP / 2 - ROW_BTN_W, this.codeBtnY, ROW_BTN_W, 20).build());
        this.codeButton = ButtonWidget.builder(GET_CODE_TEXT, b -> this.onGetCode())
                .dimensions(this.width / 2 + ROW_GAP / 2, this.codeBtnY, ROW_BTN_W, 20).build();
        this.addDrawableChild(this.codeButton);
        this.copyButton = ButtonWidget.builder(COPY_TEXT, b -> this.onCopy())
                .dimensions(this.codeBoxX() + CODE_BTN_W + 4, this.codeBoxY + (CODE_BOX_H - 20) / 2, COPY_BTN_W, 20).build();
        this.addDrawableChild(this.copyButton);
        this.updateCodeWidgets();
        this.refreshStatus();
    }

    @Override
    public void close() {
        assert this.client != null;
        this.client.setScreen(this.parent);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int x = this.panelX();
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, TITLE_Y, 0xFFFFFFFF);
        if (this.forRoom) this.drawWrapped(context, ROOM_REASON_TEXT, x, DESC_Y, 0xFFFFFF55);
        int y = this.statusY + 9 + 8;
        for (Text step : STEP_TEXTS) y = this.drawWrapped(context, step, x, y, 0xFFA0A0A0) + 2;
        if (this.code == null) return;
        int bx = this.codeBoxX();
        context.fill(bx, this.codeBoxY, bx + CODE_BTN_W, this.codeBoxY + CODE_BOX_H, BOX_BG);
        // 테두리 메서드 이름이 1.21.9 에서 바뀌었다(RoomRowIcons.glyphButton 과 같은 갈래).
        //? if >=1.21.9 {
        /*context.drawStrokedRectangle(bx, this.codeBoxY, CODE_BTN_W, CODE_BOX_H, BOX_BORDER);
        *///?} else {
        context.drawBorder(bx, this.codeBoxY, CODE_BTN_W, CODE_BOX_H, BOX_BORDER);
        //?}
        // 코드는 두 배 크기로 — 디스코드 창에 옮겨 칠 글자라 잘 보여야 한다(RelayNoticeScreen 제목과 같은 요령).
        int cx = bx + CODE_BTN_W / 2, cy = this.codeBoxY + (CODE_BOX_H - 16) / 2;
        //? if >=1.21.6 {
        /*context.getMatrices().pushMatrix();
        context.getMatrices().scale(2f, 2f);
        *///?} else {
        context.getMatrices().push();
        context.getMatrices().scale(2f, 2f, 1f);
        //?}
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(this.code.code()), cx / 2, cy / 2, CODE_COLOR);
        //? if >=1.21.6 {
        /*context.getMatrices().popMatrix();
        *///?} else {
        context.getMatrices().pop();
        //?}
        long s = this.remainingSec();
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("instant-p2p.discord_link.expires_in", s / 60 + ":" + String.format("%02d", s % 60)),
                this.width / 2, this.timeY, 0xFFA0A0A0);
    }

    private int drawWrapped(DrawContext context, Text text, int x, int y, int color) {
        for (net.minecraft.text.OrderedText line : this.textRenderer.wrapLines(text, PANEL_W)) {
            context.drawTextWithShadow(this.textRenderer, line, x, y, color);
            y += LINE_H;
        }
        return y;
    }

    private void onCopy() {
        if (this.code == null) return;
        net.minecraft.client.MinecraftClient.getInstance().keyboard.setClipboard(this.code.code());
        this.copyButton.setMessage(COPIED_TEXT);
    }

    private void setStatus(String key, Formatting color, Object... args) {
        this.statusText.setMessage(Text.translatable(key, args).formatted(color));
    }

    private void runOnClientThread(Runnable r) {
        net.minecraft.client.MinecraftClient.getInstance().execute(r);
    }
    //?}

    private void onGetCode() {
        this.statusText.setMessage(REQUESTING_TEXT);
        this.codeButton.active = false; // 응답 전 연타 방지(서버도 계정별 10초 제한)
        DiscordLink.requestCode().thenAccept(res -> this.runOnClientThread(() -> {
            this.codeButton.active = true;
            if (res.code() == null) {
                this.setStatus("instant-p2p.discord_link.err." + res.error(), red());
                return;
            }
            this.code = res.code();
            this.updateCodeWidgets();
            this.refreshStatus();
        }));
    }

    private void refreshStatus() {
        this.statusText.setMessage(CHECKING_TEXT);
        DiscordLink.fetchStatus().thenAccept(s -> this.runOnClientThread(() -> {
            if (s == null) {
                this.setStatus("instant-p2p.discord_link.status_failed", red());
            } else if (!s.linked()) {
                this.setStatus("instant-p2p.discord_link.unlinked", gray());
            } else if (!s.verified()) {
                // 연동은 돼 있지만 공식 디스코드를 나갔거나 디스코드에서 제재된 상태 — 서버가 미인증으로 본다.
                this.setStatus("instant-p2p.discord_link.linked_unverified", yellow(), s.tag());
            } else {
                this.setStatus(s.official() ? "instant-p2p.discord_link.linked_maker" : "instant-p2p.discord_link.linked",
                        green(), s.tag());
            }
        }));
    }

    //? if >=26.1 {
    /*private static ChatFormatting red() { return ChatFormatting.RED; }
    private static ChatFormatting gray() { return ChatFormatting.GRAY; }
    private static ChatFormatting yellow() { return ChatFormatting.YELLOW; }
    private static ChatFormatting green() { return ChatFormatting.GREEN; }
    *///?} else {
    private static Formatting red() { return Formatting.RED; }
    private static Formatting gray() { return Formatting.GRAY; }
    private static Formatting yellow() { return Formatting.YELLOW; }
    private static Formatting green() { return Formatting.GREEN; }
    //?}
}
