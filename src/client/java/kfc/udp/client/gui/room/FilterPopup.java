package kfc.udp.client.gui.room;

import kfc.udp.client.gui.ConfirmPopup;

import kfc.udp.client.util.P2PConfig;
//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
//?}

/**
 * 방 목록의 [필터] 창(보는 조건) — 어떤 방을 볼지(태그·채널, 방송 필터, 다른 버전 숨기기)를 한곳에 모은다. 예전엔
 * 이 셋이 방 목록 맨 위·맨 아래로 흩어져 있었다(2026-11-13 방 목록 개편, 꼴드 승인 시안 v2).
 * <p>
 * ConfirmPopup처럼 화면을 바꾸지 않고 방 목록 위에 직접 그린다 — 다른 화면으로 띄우면 뒤에 목록을 함께 그려야 하는데,
 * 1.21.x는 한 프레임에 배경 블러를 두 번 하면 멈춘다. 떠 있는 동안 방 목록은 클릭·키·휠을 전부 여기로 넘긴다.
 * 바꾼 값은 바로 P2PConfig에 저장되고 뒤의 목록이 그 자리에서 다시 걸러진다. Esc·Enter·[완료]·창 밖 클릭으로 닫는다.
 * 태그·채널은 자기 화면(ChannelScreen)이 따로 있어 그 화면으로 넘어간다.
 */
final class FilterPopup {

    private static final int PAD = 10, ROW = 24, BTN_H = 20, BOX = 17, DONE_W = 100, MIN_CTRL_W = 110, MIN_W = 220;
    // 26.3에서 키 번호 체계가 통째로 바뀌었다(Enter 257 → 40, Esc 256 → 41) — 26.x는 바닐라 상수를 그대로 쓴다.
    //? if >=26.1 {
    /*private static final int KEY_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,
            KEY_KP_ENTER = com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER,
            KEY_ESCAPE = com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
    *///?} else {
    private static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_ESCAPE = 256;
    //?}
    private static final int DIM_COLOR = 0xA0000000, BG_COLOR = 0xFF000000, BORDER_COLOR = 0xFFA0A0A0;
    private static final int LABEL_COLOR = 0xFFA0A0A0, CHECK_LABEL_COLOR = 0xFFE0E0E0;

    private boolean open;
    private Runnable onChannelSettings, onChanged;
    /** 마지막으로 그린 위치 — 클릭 판정용(한 번도 안 그렸으면 px가 -1이라 아무것도 안 맞는다). */
    private int px = -1, py, pw, ph, ctrlX, ctrlW, tagsY, cycleY, checkY, checkW, check2Y, check2W, doneX, doneY;

    boolean isOpen() {
        return this.open;
    }

    /** onChannelSettings — 태그·채널 설정 화면으로 넘어가기, onChanged — 방송 필터·버전 숨기기를 바꾼 뒤 목록 다시 거르기. */
    void open(Runnable onChannelSettings, Runnable onChanged) {
        this.onChannelSettings = onChannelSettings;
        this.onChanged = onChanged;
        this.open = true;
        this.px = -1;
    }

    /** 떠 있으면 키를 전부 삼킨다(true) — 뒤 화면의 Enter 접속·Esc 닫기·입력란 타이핑이 안 먹게. Esc·Enter는 닫기. */
    boolean keyPressed(int keyCode) {
        if (!this.open) return false;
        if (keyCode == KEY_ESCAPE || keyCode == KEY_ENTER || keyCode == KEY_KP_ENTER) this.open = false;
        return true;
    }

    void mouseClicked(double mouseX, double mouseY) {
        if (!this.open || this.px < 0) return;
        if (inside(mouseX, mouseY, this.ctrlX, this.tagsY, this.ctrlW, BTN_H)) {
            RoomListScreen.playClick();
            this.open = false;
            this.onChannelSettings.run();
        } else if (inside(mouseX, mouseY, this.ctrlX, this.cycleY, this.ctrlW, BTN_H)) {
            RoomListScreen.playClick();
            P2PConfig.BroadcastFilter[] all = P2PConfig.BroadcastFilter.values();
            P2PConfig.setBroadcastFilter(all[(P2PConfig.getBroadcastFilter().ordinal() + 1) % all.length]);
            this.onChanged.run();
        } else if (inside(mouseX, mouseY, this.px + PAD, this.checkY, this.checkW, BOX)) {
            RoomListScreen.playClick();
            P2PConfig.setHideOtherVersions(!P2PConfig.isHideOtherVersions());
            this.onChanged.run();
        } else if (inside(mouseX, mouseY, this.px + PAD, this.check2Y, this.check2W, BOX)) {
            RoomListScreen.playClick();
            P2PConfig.setServerListFirst(!P2PConfig.isServerListFirst());
        } else if (inside(mouseX, mouseY, this.doneX, this.doneY, DONE_W, BTN_H)) {
            RoomListScreen.playClick();
            this.open = false;
        } else if (!inside(mouseX, mouseY, this.px, this.py, this.pw, this.ph)) {
            this.open = false;
        }
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static String checkboxSprite(boolean checked, boolean hovered) {
        if (checked) return hovered ? "widget/checkbox_selected_highlighted" : "widget/checkbox_selected";
        return hovered ? "widget/checkbox_highlighted" : "widget/checkbox";
    }

    /** 패널 위치와 조작부 좌표를 정한다 — 라벨 열(왼쪽)과 버튼 열(오른쪽), 그 아래 체크박스 한 줄과 [완료]. 버튼 폭은
     * 언어마다 길이가 다른 문구(예: 영어 "Broadcast-allowed only")가 다 들어가게 가장 긴 것에 맞춘다. */
    private void layout(int labelW, int ctrlW, int checkW, int check2W, int screenW, int screenH) {
        this.ctrlW = ctrlW;
        this.checkW = checkW;
        this.check2W = check2W;
        this.pw = Math.max(MIN_W, Math.max(PAD + labelW + ctrlW + PAD, PAD + Math.max(checkW, check2W) + PAD));
        this.ph = PAD + 9 + 8 + ROW + ROW + BOX + 4 + BOX + 10 + BTN_H + PAD;
        this.px = (screenW - this.pw) / 2;
        this.py = Math.max(MultiplayerTabs.BOTTOM + 4, (screenH - this.ph) / 2);
        this.ctrlX = this.px + this.pw - PAD - ctrlW;
        this.tagsY = this.py + PAD + 9 + 8;
        this.cycleY = this.tagsY + ROW;
        this.checkY = this.cycleY + ROW;
        this.check2Y = this.checkY + BOX + 4;
        this.doneY = this.check2Y + BOX + 10;
        this.doneX = this.px + (this.pw - DONE_W) / 2;
    }

    // 뒤 화면의 글자·스프라이트보다 확실히 위에 그려야 해서 레이어를 올린다 — ConfirmPopup과 같은 방식(26.x nextStratum,
    // 1.21.6~ createNewRootLayer, 그 전은 즉시 그리기라 z를 400 앞으로 민다).
    //? if >=26.1 {
    /*void render(GuiGraphicsExtractor ctx, int screenW, int screenH, int mouseX, int mouseY) {
        if (!this.open) return;
        Font font = Minecraft.getInstance().font;
        String title = Component.translatable("instant-p2p.room_list.filter_title").getString();
        String tagsLabel = Component.translatable("instant-p2p.room_list.filter_tags").getString();
        String broadcastLabel = Component.translatable("instant-p2p.room_list.filter_broadcast").getString();
        String tags = Component.translatable("instant-p2p.channel.settings").getString();
        String hide = Component.translatable("instant-p2p.room_list.hide_other_versions").getString();
        String serverFirst = Component.translatable("instant-p2p.room_list.server_list_first").getString();
        String done = Component.translatable("gui.done").getString();
        int widest = font.width(tags);
        for (P2PConfig.BroadcastFilter f : P2PConfig.BroadcastFilter.values()) {
            widest = Math.max(widest, font.width(Component.translatable(
                    "instant-p2p.room_list.broadcast_filter." + RoomListScreen.broadcastFilterKey(f)).getString()));
        }
        this.layout(Math.max(font.width(tagsLabel), font.width(broadcastLabel)) + 12, Math.max(MIN_CTRL_W, widest + 12),
                BOX + 4 + font.width(hide), BOX + 4 + font.width(serverFirst), screenW, screenH);
        String broadcast = Component.translatable("instant-p2p.room_list.broadcast_filter."
                + RoomListScreen.broadcastFilterKey(P2PConfig.getBroadcastFilter())).getString();

        ctx.nextStratum();
        ctx.fill(0, 0, screenW, screenH, DIM_COLOR);
        ctx.fill(this.px, this.py, this.px + this.pw, this.py + this.ph, BORDER_COLOR);
        ctx.fill(this.px + 1, this.py + 1, this.px + this.pw - 1, this.py + this.ph - 1, BG_COLOR);
        ctx.text(font, title, this.px + (this.pw - font.width(title)) / 2, this.py + PAD, 0xFFFFFFFF);
        ctx.text(font, tagsLabel, this.px + PAD, this.tagsY + (BTN_H - 8) / 2, LABEL_COLOR);
        this.button(ctx, font, this.ctrlX, this.tagsY, this.ctrlW, tags, mouseX, mouseY);
        ctx.text(font, broadcastLabel, this.px + PAD, this.cycleY + (BTN_H - 8) / 2, LABEL_COLOR);
        this.button(ctx, font, this.ctrlX, this.cycleY, this.ctrlW, broadcast, mouseX, mouseY);
        boolean overCheck = inside(mouseX, mouseY, this.px + PAD, this.checkY, this.checkW, BOX);
        RoomListScreen.drawSprite(ctx, checkboxSprite(P2PConfig.isHideOtherVersions(), overCheck),
                this.px + PAD, this.checkY, BOX, BOX);
        ctx.text(font, hide, this.px + PAD + BOX + 4, this.checkY + (BOX - 8) / 2, CHECK_LABEL_COLOR);
        RoomListScreen.drawSprite(ctx, checkboxSprite(P2PConfig.isServerListFirst(), inside(mouseX, mouseY, this.px + PAD, this.check2Y, this.check2W, BOX)),
                this.px + PAD, this.check2Y, BOX, BOX);
        ctx.text(font, serverFirst, this.px + PAD + BOX + 4, this.check2Y + (BOX - 8) / 2, CHECK_LABEL_COLOR);
        this.button(ctx, font, this.doneX, this.doneY, DONE_W, done, mouseX, mouseY);
    }

    private void button(GuiGraphicsExtractor ctx, Font font, int x, int y, int w, String label, int mouseX, int mouseY) {
        RoomListScreen.drawSprite(ctx, inside(mouseX, mouseY, x, y, w, BTN_H) ? "widget/button_highlighted" : "widget/button",
                x, y, w, BTN_H);
        String s = font.plainSubstrByWidth(label, w - 8);
        ctx.text(font, s, x + (w - font.width(s)) / 2, y + (BTN_H - 8) / 2, 0xFFFFFFFF);
    }
    *///?} else {
    void render(DrawContext ctx, int screenW, int screenH, int mouseX, int mouseY) {
        if (!this.open) return;
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        String title = Text.translatable("instant-p2p.room_list.filter_title").getString();
        String tagsLabel = Text.translatable("instant-p2p.room_list.filter_tags").getString();
        String broadcastLabel = Text.translatable("instant-p2p.room_list.filter_broadcast").getString();
        String tags = Text.translatable("instant-p2p.channel.settings").getString();
        String hide = Text.translatable("instant-p2p.room_list.hide_other_versions").getString();
        String serverFirst = Text.translatable("instant-p2p.room_list.server_list_first").getString();
        String done = Text.translatable("gui.done").getString();
        int widest = font.getWidth(tags);
        for (P2PConfig.BroadcastFilter f : P2PConfig.BroadcastFilter.values()) {
            widest = Math.max(widest, font.getWidth(Text.translatable(
                    "instant-p2p.room_list.broadcast_filter." + RoomListScreen.broadcastFilterKey(f)).getString()));
        }
        this.layout(Math.max(font.getWidth(tagsLabel), font.getWidth(broadcastLabel)) + 12, Math.max(MIN_CTRL_W, widest + 12),
                BOX + 4 + font.getWidth(hide), BOX + 4 + font.getWidth(serverFirst), screenW, screenH);
        String broadcast = Text.translatable("instant-p2p.room_list.broadcast_filter."
                + RoomListScreen.broadcastFilterKey(P2PConfig.getBroadcastFilter())).getString();

        //? if >=1.21.6 {
        /*ctx.createNewRootLayer();
        *///?} else {
        ctx.draw();
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0f, 0f, 400f);
        //?}
        ctx.fill(0, 0, screenW, screenH, DIM_COLOR);
        ctx.fill(this.px, this.py, this.px + this.pw, this.py + this.ph, BORDER_COLOR);
        ctx.fill(this.px + 1, this.py + 1, this.px + this.pw - 1, this.py + this.ph - 1, BG_COLOR);
        ctx.drawTextWithShadow(font, title, this.px + (this.pw - font.getWidth(title)) / 2, this.py + PAD, 0xFFFFFFFF);
        ctx.drawTextWithShadow(font, tagsLabel, this.px + PAD, this.tagsY + (BTN_H - 8) / 2, LABEL_COLOR);
        this.button(ctx, font, this.ctrlX, this.tagsY, this.ctrlW, tags, mouseX, mouseY);
        ctx.drawTextWithShadow(font, broadcastLabel, this.px + PAD, this.cycleY + (BTN_H - 8) / 2, LABEL_COLOR);
        this.button(ctx, font, this.ctrlX, this.cycleY, this.ctrlW, broadcast, mouseX, mouseY);
        boolean overCheck = inside(mouseX, mouseY, this.px + PAD, this.checkY, this.checkW, BOX);
        RoomListScreen.drawSprite(ctx, checkboxSprite(P2PConfig.isHideOtherVersions(), overCheck),
                this.px + PAD, this.checkY, BOX, BOX);
        ctx.drawTextWithShadow(font, hide, this.px + PAD + BOX + 4, this.checkY + (BOX - 8) / 2, CHECK_LABEL_COLOR);
        RoomListScreen.drawSprite(ctx, checkboxSprite(P2PConfig.isServerListFirst(), inside(mouseX, mouseY, this.px + PAD, this.check2Y, this.check2W, BOX)),
                this.px + PAD, this.check2Y, BOX, BOX);
        ctx.drawTextWithShadow(font, serverFirst, this.px + PAD + BOX + 4, this.check2Y + (BOX - 8) / 2, CHECK_LABEL_COLOR);
        this.button(ctx, font, this.doneX, this.doneY, DONE_W, done, mouseX, mouseY);
        //? if <1.21.6 {
        ctx.getMatrices().pop();
        //?}
    }

    private void button(DrawContext ctx, TextRenderer font, int x, int y, int w, String label, int mouseX, int mouseY) {
        RoomListScreen.drawSprite(ctx, inside(mouseX, mouseY, x, y, w, BTN_H) ? "widget/button_highlighted" : "widget/button",
                x, y, w, BTN_H);
        String s = font.trimToWidth(label, w - 8);
        ctx.drawTextWithShadow(font, s, x + (w - font.getWidth(s)) / 2, y + (BTN_H - 8) / 2, 0xFFFFFFFF);
    }
    //?}
}
