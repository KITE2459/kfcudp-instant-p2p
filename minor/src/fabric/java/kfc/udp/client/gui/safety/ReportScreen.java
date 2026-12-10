package kfc.udp.client.gui.safety;

import kfc.udp.client.gui.room.BlockedPlayersScreen;

import kfc.udp.core.moderation.ReportClient;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
//?}

import java.util.Objects;

/**
 * 플레이어 신고 창 — 분류를 고르고(누르면 돌아간다), 하고 싶은 말을 적는다(선택, 200자).
 * 신고하면 그 앞 5분·뒤 1분의 채팅이 함께 나간다(ReportClient). 글자는 위젯이 아니라 render 에서 직접 그린다.
 */
public final class ReportScreen extends Screen {

    /** 서버 report.go 의 분류와 같은 이름 — "title"(방 제목)은 방 목록에서 따로 신고한다. */
    private static final String[] CATEGORIES = {"harass", "behavior", "money", "illegal", "other"};

    //? if >=26.1 {
    /*private static final Component TITLE_TEXT = Component.translatable("instant-p2p.report.title");
    private static final Component ROOM_TITLE_TEXT = Component.translatable("instant-p2p.report.room_heading");
    *///?} else {
    private static final Text TITLE_TEXT = Text.translatable("instant-p2p.report.title");
    private static final Text ROOM_TITLE_TEXT = Text.translatable("instant-p2p.report.room_heading");
    //?}
    /** 방 신고 창에 보이는 방 제목의 최대 폭 — 아래 입력란·버튼 줄과 같은 200. */
    private static final int ROOM_NAME_W = 200;
    /** 방 신고 창 아래에 붙는 경고문 줄 수 — lang 의 room_warn1..N 과 맞춘다. */
    private static final int ROOM_WARN_LINES = 5;

    private final Screen parent;
    private final String targetUuid;
    private final String targetName;
    /** 방 목록에서 연 방 신고면 방 코드·제목(분류는 title 하나) — 플레이어 신고면 null. */
    private final String roomCode, roomTitle;
    private int category = 0;
    private String text = "";

    /** 열기 — 부르는 화면(차단 목록)이 버전별 setScreen 을 몰라도 되게 여기서 처리한다. */
    public static void open(Screen parent, String uuid, String name) {
        open(parent, uuid, name, null, null);
    }

    /** 방 목록에서 방 자체를 신고한다(방장이 대상, 분류 "title"). */
    public static void openRoom(Screen parent, String hostUuid, String hostName, String code, String title) {
        open(parent, hostUuid, hostName, code, title);
    }

    private static void open(Screen parent, String uuid, String name, String code, String title) {
        ReportScreen s = new ReportScreen(parent, uuid, name, code, title);
        //? if >=26.1 {
        /*net.minecraft.client.Minecraft.getInstance().setScreenAndShow(s);
        *///?} else {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(s);
        //?}
    }

    private ReportScreen(Screen parent, String uuid, String name, String code, String title) {
        super(code != null ? ROOM_TITLE_TEXT : TITLE_TEXT); // 방 신고는 "방 신고" — 플레이어가 아니라 방(제목·내용)을 신고한다
        this.parent = parent;
        this.roomCode = code;
        this.roomTitle = title;
        this.targetUuid = uuid;
        this.targetName = name == null || name.isEmpty() ? uuid.substring(0, Math.min(8, uuid.length())) : name;
    }

    private int baseY() {
        if (this.roomCode == null) return this.height / 2 - 40;
        // 방 신고 창은 아래에 경고문이 붙어 키가 크다(제목 y-44 ~ 마지막 경고 줄 끝) — 기본 창(GUI 높이 240)에서도 잘리지 않게 덩어리를 가운데에 둔다.
        int span = 44 + 100 + ROOM_WARN_LINES * 12 + 9;
        return (this.height - span) / 2 + 44;
    }

    private void send() {
        if (this.roomCode != null) ReportClient.submitRoom(this.targetUuid, this.roomCode, this.roomTitle, this.text);
        else ReportClient.submit(this.targetUuid, CATEGORIES[this.category], this.text);
        BlockedPlayersScreen.blockNow(this.targetUuid, this.targetName); // 신고하면 그 사람은 자동으로 차단된다
        //? if >=26.1 {
        /*this.onClose();
        *///?} else {
        this.close();
        //?}
    }

    //? if >=26.1 {
    /*private Component categoryLabel() {
        return Component.translatable("instant-p2p.report.category", Component.translatable("instant-p2p.report.category." + (this.roomCode != null ? "title" : CATEGORIES[this.category])));
    }

    @Override
    protected void init() {
        int cx = this.width / 2, y = this.baseY();
        Button cat = this.addRenderableWidget(Button.builder(this.categoryLabel(), b -> {
            this.category = (this.category + 1) % CATEGORIES.length;
            b.setMessage(this.categoryLabel());
        }).bounds(cx - 100, y, 200, 20).build());
        cat.active = this.roomCode == null; // 방 신고는 분류가 "방 제목·내용" 하나라 돌리지 않는다
        EditBox box = new EditBox(this.font, cx - 100, y + 26, 200, 20, Component.translatable("instant-p2p.report.text_hint"));
        box.setMaxLength(200);
        box.setHint(Component.translatable("instant-p2p.report.text_hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        box.setValue(this.text);
        box.setResponder(t -> this.text = t);
        this.addRenderableWidget(box);
        this.addRenderableWidget(Button.builder(Component.translatable("instant-p2p.report.send"), b -> this.send())
                .bounds(cx - 100, y + 84, 98, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("instant-p2p.report.cancel"), b -> this.onClose())
                .bounds(cx + 2, y + 84, 98, 20).build());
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
        int cx = this.width / 2, y = this.baseY();
        boolean named = this.roomCode != null && this.roomTitle != null && !this.roomTitle.isBlank();
        context.centeredText(this.font, this.title, cx, y - (named ? 44 : 34), 0xFFFFFFFF);
        if (named) { // 신고하는 방의 제목 — 목록에서 본 그대로(칸보다 길면 끝을 줄인다)
            String shown = this.font.width(this.roomTitle) <= ROOM_NAME_W ? this.roomTitle
                    : this.font.plainSubstrByWidth(this.roomTitle, ROOM_NAME_W - this.font.width("…")) + "…";
            context.centeredText(this.font, Component.translatable("instant-p2p.report.room_name", shown), cx, y - 31, 0xFFE0E0E0);
        }
        context.centeredText(this.font, Component.translatable("instant-p2p.report.target", this.targetName), cx, y - 20, 0xFFFFFF55);
        context.centeredText(this.font, Component.translatable(this.roomCode != null ? "instant-p2p.report.room_note" : "instant-p2p.report.context_note"), cx, y + 56, 0xFFA0A0A0);
        context.centeredText(this.font, Component.translatable("instant-p2p.report.context_note2"), cx, y + 68, 0xFFA0A0A0);
        if (this.roomCode != null) { // 공방 공용 창구 경고 — 서버 안 문제를 여기로 신고하지 않게, 무시하면 역제재될 수 있다고 알린다
            for (int i = 1; i <= ROOM_WARN_LINES; i++)
                context.centeredText(this.font, Component.translatable("instant-p2p.report.room_warn" + i), cx, y + 100 + i * 12, i == 1 ? 0xFFFFAA00 : 0xFFFF7777);
        }
    }

    @Override
    public void onClose() {
        Objects.requireNonNull(this.minecraft).setScreenAndShow(this.parent);
    }
    *///?} else {
    private Text categoryLabel() {
        return Text.translatable("instant-p2p.report.category", Text.translatable("instant-p2p.report.category." + (this.roomCode != null ? "title" : CATEGORIES[this.category])));
    }

    @Override
    protected void init() {
        int cx = this.width / 2, y = this.baseY();
        ButtonWidget cat = this.addDrawableChild(ButtonWidget.builder(this.categoryLabel(), b -> {
            this.category = (this.category + 1) % CATEGORIES.length;
            b.setMessage(this.categoryLabel());
        }).dimensions(cx - 100, y, 200, 20).build());
        cat.active = this.roomCode == null; // 방 신고는 분류가 "방 제목·내용" 하나라 돌리지 않는다
        TextFieldWidget box = new TextFieldWidget(this.textRenderer, cx - 100, y + 26, 200, 20, Text.translatable("instant-p2p.report.text_hint"));
        box.setMaxLength(200);
        box.setPlaceholder(Text.translatable("instant-p2p.report.text_hint").formatted(net.minecraft.util.Formatting.DARK_GRAY));
        box.setText(this.text);
        box.setChangedListener(t -> this.text = t);
        this.addDrawableChild(box);
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("instant-p2p.report.send"), b -> this.send())
                .dimensions(cx - 100, y + 84, 98, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("instant-p2p.report.cancel"), b -> this.close())
                .dimensions(cx + 2, y + 84, 98, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int cx = this.width / 2, y = this.baseY();
        boolean named = this.roomCode != null && this.roomTitle != null && !this.roomTitle.isBlank();
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, y - (named ? 44 : 34), 0xFFFFFFFF);
        if (named) { // 신고하는 방의 제목 — 목록에서 본 그대로(칸보다 길면 끝을 줄인다)
            String shown = this.textRenderer.getWidth(this.roomTitle) <= ROOM_NAME_W ? this.roomTitle
                    : this.textRenderer.trimToWidth(this.roomTitle, ROOM_NAME_W - this.textRenderer.getWidth("…")) + "…";
            context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("instant-p2p.report.room_name", shown), cx, y - 31, 0xFFE0E0E0);
        }
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("instant-p2p.report.target", this.targetName), cx, y - 20, 0xFFFFFF55);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable(this.roomCode != null ? "instant-p2p.report.room_note" : "instant-p2p.report.context_note"), cx, y + 56, 0xFFA0A0A0);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("instant-p2p.report.context_note2"), cx, y + 68, 0xFFA0A0A0);
        if (this.roomCode != null) { // 공방 공용 창구 경고 — 서버 안 문제를 여기로 신고하지 않게, 무시하면 역제재될 수 있다고 알린다
            for (int i = 1; i <= ROOM_WARN_LINES; i++)
                context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("instant-p2p.report.room_warn" + i), cx, y + 100 + i * 12, i == 1 ? 0xFFFFAA00 : 0xFFFF7777);
        }
    }

    @Override
    public void close() {
        Objects.requireNonNull(this.client).setScreen(this.parent);
    }
    //?}
}
