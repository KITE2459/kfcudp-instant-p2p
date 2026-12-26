package kfc.udp.client.gui.room;
import kfc.udp.client.gui.Gfx;

import kfc.udp.client.KfcudpClient;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.room.Roles;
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
 * <b>태그</b>는 쉼표로 여러 개("kite2459,loggamja")를 적고, 아래에 칸으로 나뉘어 보인다. 방장이든 접속자든 태그가 하나라도 겹치면
 * 서로 보인다(P2PConfig.roomVisible, 항상 or).
 * <p>
 * 그 아래의 <b>스트리머 채널</b>은 같은 입력란·칸 모양이고 태그처럼 항상 or 다. 둘 다 최대 5개이고, 각자의 제목줄에
 * "최대 5개"가 같은 방식으로 붙는다(P2PConfig.streamerChannels, ExpelManager.streamerEntitled).
 * <p>
 * 스트리머 채널 입력란은 방 만들기 마법사(RoomWizardScreen)의 스트리머 단계처럼 치지직 채널을 검색해 입력란 아래에 목록으로 보여 준다 — 쉼표로
 * 적는 칸이라 지금 적고 있는 마지막 이름(마지막 쉼표 뒤)으로 찾고, 고르면(↑↓·Enter 또는 클릭) 그 이름을 바꿔 넣고 쉼표를 붙여 다음 이름을 바로
 * 적게 한다. 목록은 마법사와 같은 부품(StreamerDropdown)이다.
 * <p>
 * 적용을 누르면 저장하고, 공개 중인 방이 있으면 새 채널로 다시 공지한다(kfc.udp.client.room.RoomHosting.republishForChannelChange).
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
    /** 채널 하나가 칸에 보이는 폭 한도(한글 11자·영문 15자쯤)와 전체 입력 길이 한도. */
    private static final int CHANNEL_MAX_W = 99, TEXT_MAX_LENGTH = 120;
    private static final int CHIP_BG = 0xFF303030, CHIP_BORDER = 0xFFA0A0A0;
    private static final int HINT_COLOR = 0xFF808080, HINT_FULL_COLOR = 0xFFFFFF55;

    //? if >=26.1 {
    /*private static final Component TITLE_TEXT = Component.translatable("instant-p2p.channel.title");
    private static final Component HOST_DESC_TEXT = Component.translatable("instant-p2p.channel.desc");
    private static final Component WATCH_DESC_TEXT = Component.translatable("instant-p2p.channel.desc_watch");
    private static final Component TAGS_LABEL_TEXT = Component.translatable("instant-p2p.channel.tags.label");
    private static final Component MAX_HINT_TEXT = Component.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_CHANNELS);
    private static final Component STREAMER_MAX_HINT_TEXT = Component.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_STREAMER_CHANNELS);
    private static final Component STREAMER_LABEL_TEXT = Component.translatable("instant-p2p.channel.streamer.label");
    private static final Component STREAMER_HINT_TEXT = Component.translatable("instant-p2p.channel.streamer.hint");
    private static final Component STREAMER_TOOLTIP_TEXT = Component.translatable("instant-p2p.channel.streamer.tooltip");
    private static final Component MINE_PREFIX_TEXT = Component.translatable("instant-p2p.channel.streamer.mine");
    private static final Component ONLY_TEXT = Component.translatable("instant-p2p.channel.streamer.only");
    private static final Component ONLY_TOOLTIP_TEXT = Component.translatable("instant-p2p.channel.streamer.only_tooltip");
    private static final Component MINE_LACK_TEXT = Component.translatable("instant-p2p.channel.streamer.lack").withStyle(ChatFormatting.RED);
    private static final Component MINE_COPY_TEXT = Component.translatable("instant-p2p.channel.streamer.copy");
    private static final Component MINE_COPIED_TEXT = Component.translatable("instant-p2p.channel.streamer.copied");
    *///?} else {
    private static final Text TITLE_TEXT = Text.translatable("instant-p2p.channel.title");
    private static final Text HOST_DESC_TEXT = Text.translatable("instant-p2p.channel.desc");
    private static final Text WATCH_DESC_TEXT = Text.translatable("instant-p2p.channel.desc_watch");
    private static final Text TAGS_LABEL_TEXT = Text.translatable("instant-p2p.channel.tags.label");
    private static final Text MAX_HINT_TEXT = Text.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_CHANNELS);
    private static final Text STREAMER_MAX_HINT_TEXT = Text.translatable("instant-p2p.channel.max_hint", P2PConfig.MAX_STREAMER_CHANNELS);
    private static final Text STREAMER_LABEL_TEXT = Text.translatable("instant-p2p.channel.streamer.label");
    private static final Text STREAMER_HINT_TEXT = Text.translatable("instant-p2p.channel.streamer.hint");
    private static final Text STREAMER_TOOLTIP_TEXT = Text.translatable("instant-p2p.channel.streamer.tooltip");
    private static final Text MINE_PREFIX_TEXT = Text.translatable("instant-p2p.channel.streamer.mine");
    private static final Text ONLY_TEXT = Text.translatable("instant-p2p.channel.streamer.only");
    private static final Text ONLY_TOOLTIP_TEXT = Text.translatable("instant-p2p.channel.streamer.only_tooltip");
    private static final Text MINE_LACK_TEXT = Text.translatable("instant-p2p.channel.streamer.lack").formatted(Formatting.RED);
    private static final Text MINE_COPY_TEXT = Text.translatable("instant-p2p.channel.streamer.copy");
    private static final Text MINE_COPIED_TEXT = Text.translatable("instant-p2p.channel.streamer.copied");
    //?}

    private final Screen parent;
    /** true = 방 목록을 볼 때의 필터(접속자용), false = 내 방에 다는 태그(방장용) — 저장 칸이 따로다. */
    private final boolean watch;
    private String text;
    private String streamerText;
    /** 방장 화면에만 있는 "채널 지정자에게만 보이기". */
    private boolean streamerOnly = P2PConfig.isStreamerOnly();
    //? if >=26.1 {
    /*private EditBox field;
    private EditBox streamerField;
    private Button doneButton;
    private Button cancelButton;
    private PlainTextButton mineButton;
    private net.minecraft.client.gui.components.Checkbox onlyBox;
    *///?} else {
    private TextFieldWidget field;
    private TextFieldWidget streamerField;
    private ButtonWidget doneButton;
    private ButtonWidget cancelButton;
    private PressableTextWidget mineButton;
    private net.minecraft.client.gui.widget.CheckboxWidget onlyBox;
    //?}

    /** 마지막으로 위젯을 만든 "내 채널" 상태 — roles 응답이 늦게 도착해 바뀌면 tick 에서 화면을 다시 짠다. */
    private String mineBuiltKey = "";
    /** 지금 배치에 쓴 칩 줄 수·설명 줄 수 — 바뀌면 tick 이 위치만 다시 계산한다. */
    private int rowsTags = 1, rowsStreamer = 1, descLines = 4;

    // computeLayout 이 채우는 세로 위치(위에서부터 차례로).
    private int titleY, descY, tagsLabelY, fieldY, chipsY, streamerLabelY, streamerFieldY, streamerChipY, onlyY, buttonsY;

    // ---- 스트리머 검색 목록(StreamerDropdown — 방 만들기 마법사와 같이 쓴다) ----
    private final StreamerDropdown drop = new StreamerDropdown(this::isAdded, this::chooseStreamer);

    public ChannelScreen(Screen parent) {
        this(parent, false);
    }

    public ChannelScreen(Screen parent, boolean watch) {
        super(TITLE_TEXT);
        this.parent = parent;
        this.watch = watch;
        this.text = watch ? P2PConfig.getWatchChannel() : P2PConfig.getChannel();
        this.streamerText = watch ? P2PConfig.getWatchStreamerChannel() : P2PConfig.getStreamerChannel();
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

    /** 위에서부터: 제목, 설명, 태그 제목줄, 태그 입력란, 태그 칸, [스트리머 채널 제목줄 ··· 내 채널], 입력란, 칸, 완료/취소. */
    private void computeLayout() {
        int[] ys = layoutFrom(8);
        int bottom = ys[9] + 20;
        int shift = Math.min(0, Math.max(-6, this.height - bottom - 4)); // 낮은 창에서 아래가 잘리지 않게(제목이 밖으로 나가지 않는 선까지만)
        if (shift != 0) ys = layoutFrom(8 + shift);
        titleY = ys[0]; descY = ys[1]; tagsLabelY = ys[2]; fieldY = ys[3]; chipsY = ys[4];
        streamerLabelY = ys[5]; streamerFieldY = ys[6]; streamerChipY = ys[7]; onlyY = ys[8]; buttonsY = ys[9];
    }

    private int[] layoutFrom(int top) {
        int c = top;
        int title = c;
        c += 13;
        int desc = c;
        c += this.descLines * LINE_H + 4;
        int tLabel = c;
        c += 12;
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
        int only = c;
        if (!this.watch) c += 17 + 6; // 바닐라 체크박스 높이 17
        return new int[]{title, desc, tLabel, field, chips, sLabel, sField, sChip, only, c};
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
        this.field.setY(this.fieldY);
        this.streamerField.setY(this.streamerFieldY);
        if (this.mineButton != null) this.mineButton.setY(this.streamerLabelY);
        if (this.onlyBox != null) this.onlyBox.setY(this.onlyY);
        this.doneButton.setY(this.buttonsY);
        this.cancelButton.setY(this.buttonsY);
    }

    // 내 방에 다는 태그를 저장하고 열려 있는 공개 방에 다시 알린다.
    private void saveHost() {
        P2PConfig.setChannels(this.text);
        P2PConfig.setStreamerChannel(this.streamerText);
        P2PConfig.setStreamerOnly(this.streamerOnly);
        //? if >=26.1 {
        /*assert this.minecraft != null;
        kfc.udp.client.room.RoomHosting.republishForChannelChange(this.minecraft);
        *///?} else {
        assert this.client != null;
        kfc.udp.client.room.RoomHosting.republishForChannelChange(this.client);
        //?}
    }

    private void apply() {
        if (this.watch) P2PConfig.setWatch(this.text, this.streamerText);
        else this.saveHost();
        if (this.parent instanceof RoomListScreen list) list.onChannelsChanged();
        this.closeScreen();
    }

    // ======================= 스트리머 검색 목록(버전 공통) =======================

    /** 지금 적고 있는 이름 — 마지막 쉼표 뒤. */
    private String typedName() {
        return this.streamerText.substring(this.streamerText.lastIndexOf(',') + 1).trim();
    }

    /** 마지막 쉼표까지 — 이미 적어 둔 이름들. */
    private String typedHead() {
        return this.streamerText.substring(0, this.streamerText.lastIndexOf(',') + 1);
    }

    private void onStreamerInput(String text) {
        this.streamerText = text;
        if (P2PConfig.parseStreamerChannels(this.typedHead()).size() >= P2PConfig.MAX_STREAMER_CHANNELS) this.drop.close(); // 다 찼다
        else this.drop.onQuery(this.typedName());
    }

    private void tickSearch() {
        if (this.drop.isOpen() && !this.streamerField.isFocused()) this.drop.close(); // 다른 칸으로 옮기면 닫는다
        this.drop.tick(this.typedName());
    }

    /** 이미 적어 둔 이름인지 — 지금 적고 있는 마지막 이름은 빼고 본다. */
    private boolean isAdded(String name) {
        return P2PConfig.parseStreamerChannels(this.typedHead()).stream().anyMatch(s -> P2PConfig.sameStreamerChannel(s, name));
    }

    /** 고른 줄의 이름으로 지금 적고 있는 이름을 바꾸고, 아직 자리가 남으면 쉼표를 붙여 다음 이름을 바로 적게 한다. */
    private void chooseStreamer(kfc.udp.core.streamer.StreamerPicker.Row row) {
        if (row == null || this.isAdded(row.name())) return; // 고를 줄이 없거나(전부 이미 적은 이름) 이미 적은 이름
        String head = this.typedHead();
        boolean more = P2PConfig.parseStreamerChannels(head).size() + 1 < P2PConfig.MAX_STREAMER_CHANNELS;
        this.setStreamerValue(head + row.name() + (more ? "," : ""));
        this.drop.close(); // 값을 바꾸면 응답이 다시 불려 목록이 열릴 수 있다(쉼표를 안 붙인 마지막 자리) — 그래도 닫는다
    }

    // 스트리머 입력란에 초점이 있을 때만 목록이 키를 받는다(↑↓·Esc·Enter).
    private boolean handleDropKey(int key) {
        return this.streamerField.isFocused() && this.drop.keyPressed(key, this.typedName());
    }

    // 목록 위 클릭은 목록이 받고, 목록·입력란 밖을 누르면 목록만 닫는다(클릭은 그대로 아래 위젯으로 간다).
    private boolean handleDropClick(double x, double y) {
        if (this.drop.click(x, y)) return true;
        if (this.drop.isOpen() && !this.streamerField.isMouseOver(x, y)) this.drop.close();
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.drop.mouseScrolled(mouseX, mouseY, verticalAmount)) return true; // 목록 위 휠은 목록만 넘긴다
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    // 닫기 메서드 이름이 Yarn(close)과 Mojang(onClose)에서 다르다.
    private void closeScreen() {
        //? if >=26.1 {
        /*this.onClose();
        *///?} else {
        this.close();
        //?}
    }

    //? if >=26.1 {
    /*@Override
    protected void init() {
        int x = this.panelX();
        int w = this.panelW();
        this.descLines = this.font.split(this.watch ? WATCH_DESC_TEXT : HOST_DESC_TEXT, w).size();
        this.rowsTags = this.chipRows(this.chips());
        this.rowsStreamer = this.chipRows(this.streamerChips());
        this.computeLayout();

        this.field = new EditBox(this.font, x, this.fieldY, w, 20, TITLE_TEXT);
        this.field.setMaxLength(TEXT_MAX_LENGTH);
        this.field.setValue(this.text);
        this.field.setHint(Component.literal("kite2459,loggamja").withStyle(ChatFormatting.DARK_GRAY));
        this.field.setResponder(t -> this.text = t);
        this.addRenderableWidget(this.field);

        this.streamerField = new EditBox(this.font, x, this.streamerFieldY, w, 20, STREAMER_LABEL_TEXT);
        this.streamerField.setMaxLength(P2PConfig.MAX_STREAMER_CHANNEL_LENGTH * P2PConfig.MAX_STREAMER_CHANNELS + P2PConfig.MAX_STREAMER_CHANNELS);
        this.streamerField.setValue(this.streamerText);
        this.streamerField.setHint(STREAMER_HINT_TEXT.copy().withStyle(ChatFormatting.DARK_GRAY));
        this.streamerField.setTooltip(Tooltip.create(STREAMER_TOOLTIP_TEXT));
        this.streamerField.setResponder(this::onStreamerInput);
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

        if (!this.watch) {
            this.onlyBox = net.minecraft.client.gui.components.Checkbox.builder(ONLY_TEXT, this.font).maxWidth(w)
                    .pos(x, this.onlyY).selected(this.streamerOnly).onValueChange((cb, v) -> this.streamerOnly = v).build();
            this.onlyBox.setTooltip(Tooltip.create(ONLY_TOOLTIP_TEXT));
            this.addRenderableWidget(this.onlyBox);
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
        this.tickSearch();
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
        int w = this.panelW();
        context.centeredText(this.font, this.title, this.width / 2, this.titleY, 0xFFFFFFFF);
        this.drawWrapped(context, this.watch ? WATCH_DESC_TEXT : HOST_DESC_TEXT, x, this.descY, 0xFFA0A0A0);
        // 제목줄 — "라벨 최대 N개" 가 두 칸에서 같은 방식이다(오른쪽 끝은 스트리머 줄은 내 채널).
        this.drawHeading(context, TAGS_LABEL_TEXT, MAX_HINT_TEXT, this.chips().size() >= P2PConfig.MAX_CHANNELS, x, this.tagsLabelY);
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
        this.drop.draw(new Gfx(context, this.font, java.util.Objects.requireNonNull(this.minecraft).level != null),
                this.panelX(), this.streamerFieldY + 21, this.panelW(), this.height - 4, mouseX, mouseY);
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

    // 키·마우스 콜백 시그니처가 버전마다 달라(RoomWizardScreen 과 같은 3분기) 판정은 handleDropKey/handleDropClick 이 한다.
    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        return this.handleDropKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubleClick) {
        if (click.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && this.handleDropClick(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubleClick);
    }

    private void setStreamerValue(String s) {
        this.streamerField.setValue(s);
    }
    *///?} else {
    @Override
    protected void init() {
        int x = this.panelX();
        int w = this.panelW();
        this.descLines = this.textRenderer.wrapLines(this.watch ? WATCH_DESC_TEXT : HOST_DESC_TEXT, w).size();
        this.rowsTags = this.chipRows(this.chips());
        this.rowsStreamer = this.chipRows(this.streamerChips());
        this.computeLayout();

        this.field = new TextFieldWidget(this.textRenderer, x, this.fieldY, w, 20, TITLE_TEXT);
        this.field.setMaxLength(TEXT_MAX_LENGTH);
        this.field.setText(this.text);
        this.field.setPlaceholder(Text.literal("kite2459,loggamja").formatted(Formatting.DARK_GRAY));
        this.field.setChangedListener(t -> this.text = t);
        this.addDrawableChild(this.field);

        this.streamerField = new TextFieldWidget(this.textRenderer, x, this.streamerFieldY, w, 20, STREAMER_LABEL_TEXT);
        this.streamerField.setMaxLength(P2PConfig.MAX_STREAMER_CHANNEL_LENGTH * P2PConfig.MAX_STREAMER_CHANNELS + P2PConfig.MAX_STREAMER_CHANNELS);
        this.streamerField.setText(this.streamerText);
        this.streamerField.setPlaceholder(STREAMER_HINT_TEXT.copy().formatted(Formatting.DARK_GRAY));
        this.streamerField.setTooltip(Tooltip.of(STREAMER_TOOLTIP_TEXT));
        this.streamerField.setChangedListener(this::onStreamerInput);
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

        if (!this.watch) {
            this.onlyBox = net.minecraft.client.gui.widget.CheckboxWidget.builder(ONLY_TEXT, this.textRenderer).maxWidth(w)
                    .pos(x, this.onlyY).checked(this.streamerOnly).callback((cb, v) -> this.streamerOnly = v).build();
            this.onlyBox.setTooltip(Tooltip.of(ONLY_TOOLTIP_TEXT));
            this.addDrawableChild(this.onlyBox);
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
        this.tickSearch();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int x = this.panelX();
        int w = this.panelW();
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, this.titleY, 0xFFFFFFFF);
        this.drawWrapped(context, this.watch ? WATCH_DESC_TEXT : HOST_DESC_TEXT, x, this.descY, 0xFFA0A0A0);
        // 제목줄 — "라벨 최대 N개" 가 두 칸에서 같은 방식이다(오른쪽 끝은 스트리머 줄은 내 채널).
        this.drawHeading(context, TAGS_LABEL_TEXT, MAX_HINT_TEXT, this.chips().size() >= P2PConfig.MAX_CHANNELS, x, this.tagsLabelY);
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
        this.drop.draw(new Gfx(context, this.textRenderer, java.util.Objects.requireNonNull(this.client).world != null),
                this.panelX(), this.streamerFieldY + 21, this.panelW(), this.height - 4, mouseX, mouseY);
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

    // 키·마우스 콜백 시그니처가 1.21.9 에서 바뀌었다(KeyInput·Click) — 판정은 handleDropKey/handleDropClick 이 한다.
    //? if >=1.21.9 {
    /*@Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        return this.handleDropKey(input.key()) || super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubleClick) {
        if (click.button() == 0 && this.handleDropClick(click.x(), click.y())) return true;
        return super.mouseClicked(click, doubleClick);
    }
    *///?} else {
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return this.handleDropKey(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.handleDropClick(mouseX, mouseY)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }
    //?}

    private void setStreamerValue(String s) {
        this.streamerField.setText(s);
    }
    //?}
}
