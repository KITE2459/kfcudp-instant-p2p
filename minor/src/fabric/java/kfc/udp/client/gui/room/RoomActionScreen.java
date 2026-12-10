package kfc.udp.client.gui.room;
import kfc.udp.core.moderation.BanList;

import kfc.udp.client.gui.safety.ReportScreen;

import kfc.udp.client.moderation.P2PBanManager;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
//?}

import java.util.Objects;

/**
 * 방 목록에서 한 방의 ❌ 를 눌렀을 때 — 그 방장을 <b>차단</b>하거나(이미 차단했으면 해제), 이 <b>방을 신고</b>한다(분류: 방 제목·내용).
 * 방을 신고하면 방장도 자동으로 차단된다(플레이어 신고와 같다). 서버가 신고 순간의 방 기록(제목 이력·호스트·접속자)을 직접 고정해 두므로
 * 신고하는 사이 방장이 제목을 바꿔도 확인된다.
 */
final class RoomActionScreen extends Screen {

    private final Screen parent;
    private final String hostUuid, hostName, code, roomTitle;
    private final boolean blocked;

    //? if >=26.1 {
    /*private static final Component TITLE_TEXT = Component.translatable("instant-p2p.room_action.title");
    *///?} else {
    private static final Text TITLE_TEXT = Text.translatable("instant-p2p.room_action.title");
    //?}

    static void open(Screen parent, String hostUuid, String hostName, String code, String title) {
        RoomActionScreen s = new RoomActionScreen(parent, hostUuid, hostName, code, title);
        //? if >=26.1 {
        /*net.minecraft.client.Minecraft.getInstance().setScreenAndShow(s);
        *///?} else {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(s);
        //?}
    }

    private RoomActionScreen(Screen parent, String hostUuid, String hostName, String code, String title) {
        super(TITLE_TEXT);
        this.parent = parent;
        this.hostUuid = hostUuid;
        this.hostName = hostName == null || hostName.isEmpty() ? hostUuid.substring(0, Math.min(8, hostUuid.length())) : hostName;
        this.code = code;
        this.roomTitle = title == null ? "" : title;
        this.blocked = BanList.isPlayerBanned(hostUuid);
    }

    private void toggleBlock() {
        if (this.blocked) BanList.pardonPlayerByUuid(this.hostUuid);
        else BanList.banPlayer(this.hostUuid, this.hostName, "Blocked from room list.");
        this.back();
    }

    //? if >=26.1 {
    /*private void back() { this.onClose(); }

    @Override
    protected void init() {
        int cx = this.width / 2, y = this.height / 2 - 30;
        this.addRenderableWidget(Button.builder(Component.translatable(this.blocked ? "instant-p2p.room_action.unblock" : "instant-p2p.room_action.block"), b -> this.toggleBlock())
                .bounds(cx - 100, y, 200, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("instant-p2p.room_action.report"), b -> ReportScreen.openRoom(this.parent, this.hostUuid, this.hostName, this.code, this.roomTitle))
                .bounds(cx - 100, y + 26, 200, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("instant-p2p.report.cancel"), b -> this.onClose())
                .bounds(cx - 100, y + 60, 200, 20).build());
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
        int cx = this.width / 2, y = this.height / 2 - 30;
        context.centeredText(this.font, this.title, cx, y - 40, 0xFFFFFFFF);
        context.centeredText(this.font, Component.literal(this.hostName), cx, y - 26, 0xFFFFFF55);
        context.centeredText(this.font, Component.translatable("instant-p2p.room_action.note"), cx, y + 88, 0xFFA0A0A0);
    }

    @Override
    public void onClose() {
        Objects.requireNonNull(this.minecraft).setScreenAndShow(this.parent);
    }
    *///?} else {
    private void back() { this.close(); }

    @Override
    protected void init() {
        int cx = this.width / 2, y = this.height / 2 - 30;
        this.addDrawableChild(ButtonWidget.builder(Text.translatable(this.blocked ? "instant-p2p.room_action.unblock" : "instant-p2p.room_action.block"), b -> this.toggleBlock())
                .dimensions(cx - 100, y, 200, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("instant-p2p.room_action.report"), b -> ReportScreen.openRoom(this.parent, this.hostUuid, this.hostName, this.code, this.roomTitle))
                .dimensions(cx - 100, y + 26, 200, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("instant-p2p.report.cancel"), b -> this.close())
                .dimensions(cx - 100, y + 60, 200, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int cx = this.width / 2, y = this.height / 2 - 30;
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, y - 40, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(this.hostName), cx, y - 26, 0xFFFFFF55);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.translatable("instant-p2p.room_action.note"), cx, y + 88, 0xFFA0A0A0);
    }

    @Override
    public void close() {
        Objects.requireNonNull(this.client).setScreen(this.parent);
    }
    //?}
}
