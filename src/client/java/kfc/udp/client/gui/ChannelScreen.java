package kfc.udp.client.gui;

import kfc.udp.client.KfcudpClient;
import kfc.udp.client.signaling.P2PConfig;
import kfc.udp.client.signaling.Roles;
//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.PressableTextWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
//?}

import java.util.List;

/**
 * 태그 및 채널 설정 — 방 목록(접속자)과 방 설정(방장) 어디서 열어도 같은 화면.
 * <p>
 * <b>태그</b>는 쉼표로 여러 개("normal,kite2459,loggamja")를 적고, 아래에 칸으로 나뉘어 보인다. or면 태그 하나하나가 각각 채널이고, and면 전부를
 * 묶은 채널 하나로 친다 — 방장이든 접속자든 실제 채널이 하나라도 겹쳐야 서로 보인다(P2PConfig.effectiveChannels/roomVisible).
 * <p>
 * 그 아래의 <b>스트리머 채널</b>은 같은 입력란·칸 모양이고 항상 or 로만 동작한다(규칙 버튼은 위쪽 태그에만 걸린다). 둘 다 최대 5개이고, 각자의 제목줄에
 * "최대 5개"가 같은 방식으로 붙는다(P2PConfig.streamerChannels, ExpelManager.streamerEntitled).
 * <p>
 * 적용을 누르면 저장하고, 공개 중인 방이 있으면 새 채널로 다시 공지한다(KfcudpClient.republishForChannelChange).
 * <p>
 * 세로 위치는 설명이 몇 줄로 접히는지, 두 칸에 칩이 몇 줄 들어가는지에 맞춰 {@link #computeLayout}이 위에서부터 빈틈 없이 계산한다. 칩 줄 수가 바뀌면
 * tick 이 아래 위젯만 옮긴다(화면을 다시 짜지 않아 입력 중인 칸의 포커스가 안 풀린다).
 */
public class ChannelScreen extends Screen {

    /** 패널 폭 상한 — 창이 좁으면 양쪽 여백 6씩 남기고 줄인다. */
    private static final int PANEL_MAX_W = 220;
    private static final int LINE_H = 10;
    private static final int CHIP_H = 14, CHIP_PAD = 4, CHIP_GAP = 4;
    /** 칩이 차지할 수 있는 최대 줄 수 — 넘치면 "…" 로 줄인다(화면 높이를 지키려고). */
    private static final int CHIP_ROWS_MAX = 2;
    /** 규칙 버튼(태그 입력란 오른쪽 위)의 폭·높이. */
    private static final int RULE_W = 112, RULE_H = 16;
    /** 채널 하나가 칸에 보이는 폭 한도(한글 11자·영문 15자쯤)와 전체 입력 길이 한도. */
    private static final int CHANNEL_MAX_W = 99, TEXT_MAX_LENGTH = 120;
    private static final int CHIP_BG = 0xFF303030, CHIP_BORDER = 0xFFA0A0A0;
    private static final int HINT_COLOR = 0xFF808080, HINT_FULL_COLOR = 0xFFFFFF55;

    //? if >=26.1 {
    /*private static final Component TITLE_TEXT = Component.translatable("instant-p2p.channel.title");
    private static final Component DESC_TEXT = Component.translatable("instant-p2p.channel.desc");
    private static final Component RULE_TOOLTIP_TEXT = Component.translatable("instant-p2p.channel.rule.tooltip");
    private static final Component TAGS_LABEL_TEXT = Component.translatable("instant-p2p.channel.tags.label");
    private static final Component MAX_HINT_TEXT = Component.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_CHANNELS);
    private static final Component STREAMER_MAX_HINT_TEXT = Component.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_STREAMER_CHANNELS);
    private static final Component STREAMER_LABEL_TEXT = Component.translatable("instant-p2p.channel.streamer.label");
    private static final Component STREAMER_HINT_TEXT = Component.translatable("instant-p2p.channel.streamer.hint");
    private static final Component STREAMER_TOOLTIP_TEXT = Component.translatable("instant-p2p.channel.streamer.tooltip");
    private static final Component MINE_PREFIX_TEXT = Component.translatable("instant-p2p.channel.streamer.mine");
    private static final Component MINE_LACK_TEXT = Component.translatable("instant-p2p.channel.streamer.lack").withStyle(ChatFormatting.RED);
    private static final Component MINE_COPY_TEXT = Component.translatable("instant-p2p.channel.streamer.copy");
    private static final Component MINE_COPIED_TEXT = Component.translatable("instant-p2p.channel.streamer.copied");
    *///?} else {
    private static final Text TITLE_TEXT = Text.translatable("instant-p2p.channel.title");
    private static final Text DESC_TEXT = Text.translatable("instant-p2p.channel.desc");
    private static final Text RULE_TOOLTIP_TEXT = Text.translatable("instant-p2p.channel.rule.tooltip");
    private static final Text TAGS_LABEL_TEXT = Text.translatable("instant-p2p.channel.tags.label");
    private static final Text MAX_HINT_TEXT = Text.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_CHANNELS);
    private static final Text STREAMER_MAX_HINT_TEXT = Text.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_STREAMER_CHANNELS);
    private static final Text STREAMER_LABEL_TEXT = Text.translatable("instant-p2p.channel.streamer.label");
    private static final Text STREAMER_HINT_TEXT = Text.translatable("instant-p2p.channel.streamer.hint");
    private static final Text STREAMER_TOOLTIP_TEXT = Text.translatable("instant-p2p.channel.streamer.tooltip");
    private static final Text MINE_PREFIX_TEXT = Text.translatable("instant-p2p.channel.streamer.mine");
    private static final Text MINE_LACK_TEXT = Text.translatable("instant-p2p.channel.streamer.lack").formatted(Formatting.RED);
    private static final Text MINE_COPY_TEXT = Text.translatable("instant-p2p.channel.streamer.copy");
    private static final Text MINE_COPIED_TEXT = Text.translatable("instant-p2p.channel.streamer.copied");
    //?}

    private final Screen parent;
    private String text = P2PConfig.getChannel();
    private String streamerText = P2PConfig.getStreamerChannel();
    private boolean and = P2PConfig.isChannelAnd();
    //? if >=26.1 {
    /*private EditBox field;
    private EditBox streamerField;
    private Button ruleButton;
    private Button doneButton;
    private Button cancelButton;
    private PlainTextButton mineButton;
    *///?} else {
    private TextFieldWidget field;
    private TextFieldWidget streamerField;
    private ButtonWidget ruleButton;
    private ButtonWidget doneButton;
    private ButtonWidget cancelButton;
    private PressableTextWidget mineButton;
    //?}

    /** 마지막으로 위젯을 만든 "내 채널" 상태 — roles 응답이 늦게 도착해 바뀌면 tick 에서 화면을 다시 짠다. */
    private String mineBuiltKey = "";
    /** 지금 배치에 쓴 칩 줄 수·설명 줄 수 — 바뀌면 tick 이 위치만 다시 계산한다. */
    private int rowsTags = 1, rowsStreamer = 1, descLines = 4;

    // computeLayout 이 채우는 세로 위치(위에서부터 차례로).
    private int titleY, descY, ruleY, fieldY, chipsY, streamerLabelY, streamerFieldY, streamerChipY, buttonsY;

    public ChannelScreen(Screen parent) {
        super(TITLE_TEXT);
        this.parent = parent;
        Roles.refreshAsync(); // "내 채널"(연동된 치지직 채널) 표시가 최신이도록 — 응답이 오면 tick 이 화면을 다시 짠다
    }

    private int panelW() {
        return Math.min(PANEL_MAX_W, this.width - 12);
    }

    private int panelX() {
        return this.width / 2 - this.panelW() / 2;
    }

    private List<String> chips() {
        return P2PConfig.parseChannels(this.text);
    }

    /** 스트리머 채널 칸 — 쉼표로 적은 이름들(최대 {@link P2PConfig#MAX_STREAMER_CHANNELS}개). */
    private List<String> streamerChips() {
        return P2PConfig.parseStreamerChannels(this.streamerText);
    }

    /** 위에서부터: 제목, 설명, [태그 제목줄 ··· 규칙 버튼], 태그 입력란, 태그 칸, [스트리머 채널 제목줄 ··· 내 채널], 입력란, 칸, 완료/취소. */
    private void computeLayout() {
        int[] ys = layoutFrom(8);
        int bottom = ys[8] + 20;
        int shift = Math.min(0, Math.max(-6, this.height - bottom - 4)); // 낮은 창에서 아래가 잘리지 않게(제목이 밖으로 나가지 않는 선까지만)
        if (shift != 0) ys = layoutFrom(8 + shift);
        titleY = ys[0]; descY = ys[1]; ruleY = ys[2]; fieldY = ys[3]; chipsY = ys[4];
        streamerLabelY = ys[5]; streamerFieldY = ys[6]; streamerChipY = ys[7]; buttonsY = ys[8];
    }

    private int[] layoutFrom(int top) {
        int c = top;
        int title = c;
        c += 13;
        int desc = c;
        c += this.descLines * LINE_H + 4;
        int rule = c;
        c += RULE_H + 2;
        int field = c;
        c += 20 + 3;
        int chips = c;
        c += rowsHeight(this.rowsTags) + 5;
        int sLabel = c;
        c += 12;
        int sField = c;
        c += 20 + 3;
        int sChip = c;
        c += rowsHeight(this.rowsStreamer) + 6;
        return new int[]{title, desc, rule, field, chips, sLabel, sField, sChip, c};
    }

    private static int rowsHeight(int rows) {
        return rows * CHIP_H + (rows - 1) * CHIP_GAP;
    }

    /** 내 연동 채널 이름 — 서버가 서명한 roles 에 있으면(= 연동돼 있고 팔로워 조건을 채웠으면) 그 이름, 아니면 null. */
    private String mineName() {
        java.util.UUID me = myUuid();
        return me == null || !Roles.isLoaded() ? null : Roles.streamerName(me);
    }

    /** 내 채널 표시 상태를 한 문자열로 — 바뀌면 위젯을 다시 만든다(안 읽음 / 조건 부족 / 이름). */
    private String mineKey() {
        if (!Roles.isLoaded()) return "-";
        String n = this.mineName();
        return n == null ? "x" : "n:" + n;
    }

    /** 칩 줄 수가 바뀌었으면 위치를 다시 계산하고 아래 위젯만 옮긴다. */
    private void relayoutIfNeeded() {
        int t = this.chipRows(this.chips()), s = this.chipRows(this.streamerChips());
        if (t == this.rowsTags && s == this.rowsStreamer) return;
        this.rowsTags = t;
        this.rowsStreamer = s;
        this.computeLayout();
        this.ruleButton.setY(this.ruleY);
        this.field.setY(this.fieldY);
        this.streamerField.setY(this.streamerFieldY);
        if (this.mineButton != null) this.mineButton.setY(this.streamerLabelY);
        this.doneButton.setY(this.buttonsY);
        this.cancelButton.setY(this.buttonsY);
    }

    private void apply() {
        P2PConfig.setChannels(this.text);
        P2PConfig.setChannelAnd(this.and);
        P2PConfig.setStreamerChannel(this.streamerText);
        //? if >=26.1 {
        /*assert this.minecraft != null;
        KfcudpClient.republishForChannelChange(this.minecraft);
        *///?} else {
        assert this.client != null;
        KfcudpClient.republishForChannelChange(this.client);
        //?}
        if (this.parent instanceof RoomListScreen list) list.onChannelsChanged();
        this.closeScreen();
    }

    // 닫기 메서드 이름이 Yarn(close)과 Mojang(onClose)에서 다르다.
    private void closeScreen() {
        //? if >=26.1 {
        /*this.onClose();
        *///?} else {
        this.close();
        //?}
    }

    private void toggleRule() {
        this.and = !this.and;
        this.updateRuleLabel();
    }

    //? if >=26.1 {
    /*private void updateRuleLabel() {
        this.ruleButton.setMessage(Component.translatable(this.and ? "instant-p2p.channel.rule.and" : "instant-p2p.channel.rule.or"));
    }

    @Override
    protected void init() {
        int x = this.panelX();
        int w = this.panelW();
        this.descLines = this.font.split(DESC_TEXT, w).size();
        this.rowsTags = this.chipRows(this.chips());
        this.rowsStreamer = this.chipRows(this.streamerChips());
        this.computeLayout();

        this.ruleButton = Button.builder(Component.empty(), b -> this.toggleRule())
                .bounds(x + w - RULE_W, this.ruleY, RULE_W, RULE_H).build();
        this.ruleButton.setTooltip(Tooltip.create(RULE_TOOLTIP_TEXT));
        this.updateRuleLabel();
        this.addRenderableWidget(this.ruleButton);

        this.field = new EditBox(this.font, x, this.fieldY, w, 20, TITLE_TEXT);
        this.field.setMaxLength(TEXT_MAX_LENGTH);
        this.field.setValue(this.text);
        this.field.setHint(Component.literal("normal,kite2459,loggamja").withStyle(ChatFormatting.DARK_GRAY));
        this.field.setResponder(t -> this.text = t);
        this.addRenderableWidget(this.field);

        this.streamerField = new EditBox(this.font, x, this.streamerFieldY, w, 20, STREAMER_LABEL_TEXT);
        this.streamerField.setMaxLength(P2PConfig.MAX_STREAMER_CHANNEL_LENGTH * P2PConfig.MAX_STREAMER_CHANNELS + P2PConfig.MAX_STREAMER_CHANNELS);
        this.streamerField.setValue(this.streamerText);
        this.streamerField.setHint(STREAMER_HINT_TEXT.copy().withStyle(ChatFormatting.DARK_GRAY));
        this.streamerField.setTooltip(Tooltip.create(STREAMER_TOOLTIP_TEXT));
        this.streamerField.setResponder(t -> this.streamerText = t);
        this.addRenderableWidget(this.streamerField);

        this.mineBuiltKey = this.mineKey();
        this.mineButton = null;
        String mine = this.mineName();
        if (mine != null) {
            Component shown = Component.literal(this.font.plainSubstrByWidth(mine, this.mineAvail())).withStyle(ChatFormatting.GREEN);
            int mw = this.font.width(shown);
            this.mineButton = new PlainTextButton(x + w - mw, this.streamerLabelY, mw, 9, shown, b -> this.copyMine(mine), this.font);
            this.mineButton.setTooltip(Tooltip.create(MINE_COPY_TEXT));
            this.addRenderableWidget(this.mineButton);
        }

        this.doneButton = Button.builder(CommonComponents.GUI_DONE, b -> this.apply())
                .bounds(x, this.buttonsY, w / 2 - 4, 20).build();
        this.cancelButton = Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
                .bounds(x + w / 2 + 4, this.buttonsY, w / 2 - 4, 20).build();
        this.addRenderableWidget(this.doneButton);
        this.addRenderableWidget(this.cancelButton);
        this.setInitialFocus(this.field);
    }

    @Override
    public void onClose() {
        assert this.minecraft != null;
        this.minecraft.setScreenAndShow(this.parent);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.mineKey().equals(this.mineBuiltKey)) this.rebuildWidgets();
        else this.relayoutIfNeeded();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
        int x = this.panelX();
        int w = this.panelW();
        context.centeredText(this.font, this.title, this.width / 2, this.titleY, 0xFFFFFFFF);
        this.drawWrapped(context, DESC_TEXT, x, this.descY, 0xFFA0A0A0);
        // 제목줄 — "라벨 최대 N개" 가 두 칸에서 같은 방식이다(오른쪽 끝은 각각 규칙 버튼 / 내 채널).
        this.drawHeading(context, TAGS_LABEL_TEXT, MAX_HINT_TEXT, this.chips().size() >= P2PConfig.MAX_CHANNELS, x, this.ruleY + 4);
        this.drawChips(context, this.chips(), x, this.chipsY);
        this.drawHeading(context, STREAMER_LABEL_TEXT, STREAMER_MAX_HINT_TEXT, this.streamerChips().size() >= P2PConfig.MAX_STREAMER_CHANNELS, x, this.streamerLabelY);
        // 오른쪽 끝: "내 채널: <이름>" — 이름은 위젯(초록, 클릭하면 복사)이 그리고, 조건이 안 되면 여기서 빨간 글씨로 직접 그린다.
        if (Roles.isLoaded()) {
            String mine = this.mineName();
            int nameW = mine == null ? this.font.width(MINE_LACK_TEXT) : this.font.width(this.font.plainSubstrByWidth(mine, this.mineAvail()));
            int prefixX = x + w - nameW - this.font.width(MINE_PREFIX_TEXT);
            context.text(this.font, MINE_PREFIX_TEXT, prefixX, this.streamerLabelY, 0xFFA0A0A0);
            if (mine == null) context.text(this.font, MINE_LACK_TEXT, x + w - nameW, this.streamerLabelY, 0xFFFFFFFF);
        }
        this.drawChips(context, this.streamerChips(), x, this.streamerChipY);
    }

    // 라벨(흰색) 뒤에 "최대 N개"(회색, 가득 차면 노란색).
    private void drawHeading(GuiGraphicsExtractor context, Component label, Component hint, boolean full, int x, int y) {
        context.text(this.font, label, x, y, 0xFFFFFFFF);
        context.text(this.font, hint, x + this.font.width(label) + 6, y, full ? HINT_FULL_COLOR : HINT_COLOR);
    }

    // 이름 위젯에 쓸 수 있는 폭 — 라벨·"최대 N개"·"내 채널: " 을 뺀 나머지. 긴 이름은 잘라 보이되 복사는 전체 이름이다.
    private int mineAvail() {
        return Math.max(24, this.panelW() - this.font.width(STREAMER_LABEL_TEXT) - this.font.width(STREAMER_MAX_HINT_TEXT) - 18 - this.font.width(MINE_PREFIX_TEXT));
    }

    private static java.util.UUID myUuid() {
        return net.minecraft.client.Minecraft.getInstance().getUser().getProfileId();
    }

    private void copyMine(String name) {
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(name);
        if (this.mineButton != null) this.mineButton.setTooltip(Tooltip.create(MINE_COPIED_TEXT));
    }

    // 칩이 몇 줄이 되는지(1~CHIP_ROWS_MAX) — drawChips 와 같은 줄바꿈 규칙.
    private int chipRows(List<String> chips) {
        int cx = 0, rows = 1;
        for (String chip : chips) {
            int cw = this.font.width(this.font.plainSubstrByWidth(chip, CHANNEL_MAX_W)) + 2 * CHIP_PAD;
            if (cx + cw > this.panelW() && cx > 0) { cx = 0; rows++; }
            cx += cw + CHIP_GAP;
        }
        return Math.min(rows, CHIP_ROWS_MAX);
    }

    // 채널 칸 — 폭이 넘치면 다음 줄로, 두 줄을 넘으면 "…" 로 줄인다.
    private void drawChips(GuiGraphicsExtractor context, List<String> chips, int x, int y) {
        int cx = x, cy = y, row = 1;
        for (String chip : chips) {
            String label = this.font.plainSubstrByWidth(chip, CHANNEL_MAX_W);
            int cw = this.font.width(label) + 2 * CHIP_PAD;
            if (cx + cw > x + this.panelW() && cx > x) { cx = x; cy += CHIP_H + CHIP_GAP; row++; }
            if (row > CHIP_ROWS_MAX) { context.text(this.font, "…", cx, cy + 3, 0xFFA0A0A0); return; }
            context.fill(cx, cy, cx + cw, cy + CHIP_H, CHIP_BG);
            context.outline(cx, cy, cw, CHIP_H, CHIP_BORDER);
            context.text(this.font, label, cx + CHIP_PAD, cy + 3, 0xFFFFFFFF);
            cx += cw + CHIP_GAP;
        }
    }

    // 패널 폭에 맞춰 줄바꿈해서 그린다 — 설명 문장이 언어에 따라 한 줄을 넘는다.
    private void drawWrapped(GuiGraphicsExtractor context, Component text, int x, int y, int color) {
        for (net.minecraft.util.FormattedCharSequence line : this.font.split(text, this.panelW())) {
            context.text(this.font, line, x, y, color);
            y += LINE_H;
        }
    }
    *///?} else {
    private void updateRuleLabel() {
        this.ruleButton.setMessage(Text.translatable(this.and ? "instant-p2p.channel.rule.and" : "instant-p2p.channel.rule.or"));
    }

    @Override
    protected void init() {
        int x = this.panelX();
        int w = this.panelW();
        this.descLines = this.textRenderer.wrapLines(DESC_TEXT, w).size();
        this.rowsTags = this.chipRows(this.chips());
        this.rowsStreamer = this.chipRows(this.streamerChips());
        this.computeLayout();

        this.ruleButton = ButtonWidget.builder(Text.empty(), b -> this.toggleRule())
                .dimensions(x + w - RULE_W, this.ruleY, RULE_W, RULE_H).build();
        this.ruleButton.setTooltip(Tooltip.of(RULE_TOOLTIP_TEXT));
        this.updateRuleLabel();
        this.addDrawableChild(this.ruleButton);

        this.field = new TextFieldWidget(this.textRenderer, x, this.fieldY, w, 20, TITLE_TEXT);
        this.field.setMaxLength(TEXT_MAX_LENGTH);
        this.field.setText(this.text);
        this.field.setPlaceholder(Text.literal("normal,kite2459,loggamja").formatted(Formatting.DARK_GRAY));
        this.field.setChangedListener(t -> this.text = t);
        this.addDrawableChild(this.field);

        this.streamerField = new TextFieldWidget(this.textRenderer, x, this.streamerFieldY, w, 20, STREAMER_LABEL_TEXT);
        this.streamerField.setMaxLength(P2PConfig.MAX_STREAMER_CHANNEL_LENGTH * P2PConfig.MAX_STREAMER_CHANNELS + P2PConfig.MAX_STREAMER_CHANNELS);
        this.streamerField.setText(this.streamerText);
        this.streamerField.setPlaceholder(STREAMER_HINT_TEXT.copy().formatted(Formatting.DARK_GRAY));
        this.streamerField.setTooltip(Tooltip.of(STREAMER_TOOLTIP_TEXT));
        this.streamerField.setChangedListener(t -> this.streamerText = t);
        this.addDrawableChild(this.streamerField);

        this.mineBuiltKey = this.mineKey();
        this.mineButton = null;
        String mine = this.mineName();
        if (mine != null) {
            Text shown = Text.literal(this.textRenderer.trimToWidth(mine, this.mineAvail())).formatted(Formatting.GREEN);
            int mw = this.textRenderer.getWidth(shown);
            this.mineButton = new PressableTextWidget(x + w - mw, this.streamerLabelY, mw, 9, shown, b -> this.copyMine(mine), this.textRenderer);
            this.mineButton.setTooltip(Tooltip.of(MINE_COPY_TEXT));
            this.addDrawableChild(this.mineButton);
        }

        this.doneButton = ButtonWidget.builder(ScreenTexts.DONE, b -> this.apply())
                .dimensions(x, this.buttonsY, w / 2 - 4, 20).build();
        this.cancelButton = ButtonWidget.builder(ScreenTexts.CANCEL, b -> this.close())
                .dimensions(x + w / 2 + 4, this.buttonsY, w / 2 - 4, 20).build();
        this.addDrawableChild(this.doneButton);
        this.addDrawableChild(this.cancelButton);
        this.setInitialFocus(this.field);
    }

    @Override
    public void close() {
        assert this.client != null;
        this.client.setScreen(this.parent);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.mineKey().equals(this.mineBuiltKey)) this.clearAndInit();
        else this.relayoutIfNeeded();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int x = this.panelX();
        int w = this.panelW();
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, this.titleY, 0xFFFFFFFF);
        this.drawWrapped(context, DESC_TEXT, x, this.descY, 0xFFA0A0A0);
        // 제목줄 — "라벨 최대 N개" 가 두 칸에서 같은 방식이다(오른쪽 끝은 각각 규칙 버튼 / 내 채널).
        this.drawHeading(context, TAGS_LABEL_TEXT, MAX_HINT_TEXT, this.chips().size() >= P2PConfig.MAX_CHANNELS, x, this.ruleY + 4);
        this.drawChips(context, this.chips(), x, this.chipsY);
        this.drawHeading(context, STREAMER_LABEL_TEXT, STREAMER_MAX_HINT_TEXT, this.streamerChips().size() >= P2PConfig.MAX_STREAMER_CHANNELS, x, this.streamerLabelY);
        // 오른쪽 끝: "내 채널: <이름>" — 이름은 위젯(초록, 클릭하면 복사)이 그리고, 조건이 안 되면 여기서 빨간 글씨로 직접 그린다.
        if (Roles.isLoaded()) {
            String mine = this.mineName();
            int nameW = mine == null ? this.textRenderer.getWidth(MINE_LACK_TEXT) : this.textRenderer.getWidth(this.textRenderer.trimToWidth(mine, this.mineAvail()));
            int prefixX = x + w - nameW - this.textRenderer.getWidth(MINE_PREFIX_TEXT);
            context.drawTextWithShadow(this.textRenderer, MINE_PREFIX_TEXT, prefixX, this.streamerLabelY, 0xFFA0A0A0);
            if (mine == null) context.drawTextWithShadow(this.textRenderer, MINE_LACK_TEXT, x + w - nameW, this.streamerLabelY, 0xFFFFFFFF);
        }
        this.drawChips(context, this.streamerChips(), x, this.streamerChipY);
    }

    // 라벨(흰색) 뒤에 "최대 N개"(회색, 가득 차면 노란색).
    private void drawHeading(DrawContext context, Text label, Text hint, boolean full, int x, int y) {
        context.drawTextWithShadow(this.textRenderer, label, x, y, 0xFFFFFFFF);
        context.drawTextWithShadow(this.textRenderer, hint, x + this.textRenderer.getWidth(label) + 6, y, full ? HINT_FULL_COLOR : HINT_COLOR);
    }

    // 이름 위젯에 쓸 수 있는 폭 — 라벨·"최대 N개"·"내 채널: " 을 뺀 나머지. 긴 이름은 잘라 보이되 복사는 전체 이름이다.
    private int mineAvail() {
        return Math.max(24, this.panelW() - this.textRenderer.getWidth(STREAMER_LABEL_TEXT) - this.textRenderer.getWidth(STREAMER_MAX_HINT_TEXT) - 18 - this.textRenderer.getWidth(MINE_PREFIX_TEXT));
    }

    private static java.util.UUID myUuid() {
        return net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
    }

    private void copyMine(String name) {
        net.minecraft.client.MinecraftClient.getInstance().keyboard.setClipboard(name);
        if (this.mineButton != null) this.mineButton.setTooltip(Tooltip.of(MINE_COPIED_TEXT));
    }

    // 칩이 몇 줄이 되는지(1~CHIP_ROWS_MAX) — drawChips 와 같은 줄바꿈 규칙.
    private int chipRows(List<String> chips) {
        int cx = 0, rows = 1;
        for (String chip : chips) {
            int cw = this.textRenderer.getWidth(this.textRenderer.trimToWidth(chip, CHANNEL_MAX_W)) + 2 * CHIP_PAD;
            if (cx + cw > this.panelW() && cx > 0) { cx = 0; rows++; }
            cx += cw + CHIP_GAP;
        }
        return Math.min(rows, CHIP_ROWS_MAX);
    }

    // 채널 칸 — 폭이 넘치면 다음 줄로, 두 줄을 넘으면 "…" 로 줄인다.
    private void drawChips(DrawContext context, List<String> chips, int x, int y) {
        int cx = x, cy = y, row = 1;
        for (String chip : chips) {
            String label = this.textRenderer.trimToWidth(chip, CHANNEL_MAX_W);
            int cw = this.textRenderer.getWidth(label) + 2 * CHIP_PAD;
            if (cx + cw > x + this.panelW() && cx > x) { cx = x; cy += CHIP_H + CHIP_GAP; row++; }
            if (row > CHIP_ROWS_MAX) { context.drawTextWithShadow(this.textRenderer, Text.literal("…"), cx, cy + 3, 0xFFA0A0A0); return; }
            context.fill(cx, cy, cx + cw, cy + CHIP_H, CHIP_BG);
            drawBox(context, cx, cy, cw, CHIP_H, CHIP_BORDER);
            context.drawTextWithShadow(this.textRenderer, Text.literal(label), cx + CHIP_PAD, cy + 3, 0xFFFFFFFF);
            cx += cw + CHIP_GAP;
        }
    }

    // 패널 폭에 맞춰 줄바꿈해서 그린다 — 설명 문장이 언어에 따라 한 줄을 넘는다.
    private void drawWrapped(DrawContext context, Text text, int x, int y, int color) {
        for (net.minecraft.text.OrderedText line : this.textRenderer.wrapLines(text, this.panelW())) {
            context.drawTextWithShadow(this.textRenderer, line, x, y, color);
            y += LINE_H;
        }
    }

    // 테두리 그리기 이름이 1.21.9에서 drawBorder → drawStrokedRectangle로 바뀌었다.
    private static void drawBox(DrawContext context, int x, int y, int w, int h, int color) {
        //? if >=1.21.9 {
        /*context.drawStrokedRectangle(x, y, w, h, color);
        *///?} else {
        context.drawBorder(x, y, w, h, color);
        //?}
    }
    //?}
}
