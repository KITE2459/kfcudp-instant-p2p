package kfc.udp.client.gui;

//? if >=26.1 {
/*import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
//?}

import java.util.List;

/**
 * 멀티플레이 화면 맨 위의 [서버 목록 | 커스텀 방] 탭 줄. 커스텀 방은 멀티플레이 안의 기능이라(개발자 의도),
 * 바닐라 멀티플레이 화면과 방 목록 화면(RoomListScreen)이 같은 자리에 같은 탭을 그려 한 화면의 두 탭처럼 보이게 한다.
 * <p>
 * 바닐라 탭 부품(TabButton·TabManager·Tab)은 쓰지 않는다 — Tab 인터페이스 메서드가 1.21.9·26.1·26.3에서 바뀌고
 * 26.3에선 TabButton이 추상 클래스가 돼서 버전마다 따로 구현해야 한다. 그래서 바닐라 탭 스프라이트(widget/tab*)를
 * 직접 그리고, 클릭은 같은 자리의 투명 버튼이 받는다(방 목록 칸과 같은 방식). 버튼 글자는 비워 둔다 —
 * alpha 0이어도 글자는 불투명하게 그려지는 버전이 있어서.
 * <p>
 * 탭 아래 끝(BOTTOM)은 바닐라 멀티플레이 화면의 서버 목록이 시작하는 높이(1.21.8 이하 32, 1.21.9 이상 33)에 맞췄다.
 */
public final class MultiplayerTabs {
    public static final int TAB_Y = 8;
    public static final int TAB_H = 24;
    public static final int TAB_W = 100;
    public static final int BOTTOM = TAB_Y + TAB_H;

    private static final int SELECTED_COLOR = 0xFFFFFFFF;
    private static final int UNSELECTED_COLOR = 0xFFA0A0A0;

    private MultiplayerTabs() {
    }

    private static int left(int screenWidth) {
        return screenWidth / 2 - TAB_W;
    }

    private static boolean hit(int x, int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + TAB_W && mouseY >= TAB_Y && mouseY < TAB_Y + TAB_H;
    }

    private static String sprite(boolean selected, boolean hovered) {
        if (selected) return hovered ? "widget/tab_selected_highlighted" : "widget/tab_selected";
        return hovered ? "widget/tab_highlighted" : "widget/tab";
    }

    //? if >=26.1 {
    /*private static final Component SERVERS_TEXT = Component.translatable("instant-p2p.tabs.servers");
    private static final Component CUSTOM_ROOMS_TEXT = Component.translatable("instant-p2p.tabs.custom_rooms");

    // 클릭 판정용 투명 버튼 두 개(서버 목록, 커스텀 방). 그림은 render가 그린다.
    public static List<Button> buttons(int screenWidth, Runnable onServers, Runnable onCustomRooms) {
        int x = left(screenWidth);
        Button servers = Button.builder(Component.empty(), b -> onServers.run()).bounds(x, TAB_Y, TAB_W, TAB_H).build();
        Button customRooms = Button.builder(Component.empty(), b -> onCustomRooms.run()).bounds(x + TAB_W, TAB_Y, TAB_W, TAB_H).build();
        servers.setAlpha(0.0F);
        customRooms.setAlpha(0.0F);
        return List.of(servers, customRooms);
    }

    public static void render(GuiGraphicsExtractor context, Font font, int screenWidth, int mouseX, int mouseY, boolean customRoomsSelected) {
        int x = left(screenWidth);
        drawTab(context, font, SERVERS_TEXT, x, !customRoomsSelected, mouseX, mouseY);
        drawTab(context, font, CUSTOM_ROOMS_TEXT, x + TAB_W, customRoomsSelected, mouseX, mouseY);
    }

    // 바닐라 탭처럼 고른 탭은 흰 글자에 밑줄, 안 고른 탭은 회색 글자.
    private static void drawTab(GuiGraphicsExtractor context, Font font, Component label, int x, boolean selected, int mouseX, int mouseY) {
        RoomListScreen.drawSprite(context, sprite(selected, hit(x, mouseX, mouseY)), x, TAB_Y, TAB_W, TAB_H);
        context.centeredText(font, label, x + TAB_W / 2, TAB_Y + (TAB_H - 9) / 2, selected ? SELECTED_COLOR : UNSELECTED_COLOR);
        if (selected) {
            int w = Math.min(font.width(label), TAB_W - 4);
            int ux = x + (TAB_W - w) / 2;
            context.fill(ux, TAB_Y + TAB_H - 3, ux + w, TAB_Y + TAB_H - 2, SELECTED_COLOR);
        }
    }
    *///?} else {
    private static final Text SERVERS_TEXT = Text.translatable("instant-p2p.tabs.servers");
    private static final Text CUSTOM_ROOMS_TEXT = Text.translatable("instant-p2p.tabs.custom_rooms");

    // 클릭 판정용 투명 버튼 두 개(서버 목록, 커스텀 방). 그림은 render가 그린다.
    public static List<ButtonWidget> buttons(int screenWidth, Runnable onServers, Runnable onCustomRooms) {
        int x = left(screenWidth);
        ButtonWidget servers = ButtonWidget.builder(Text.empty(), b -> onServers.run()).dimensions(x, TAB_Y, TAB_W, TAB_H).build();
        ButtonWidget customRooms = ButtonWidget.builder(Text.empty(), b -> onCustomRooms.run()).dimensions(x + TAB_W, TAB_Y, TAB_W, TAB_H).build();
        servers.setAlpha(0.0F);
        customRooms.setAlpha(0.0F);
        return List.of(servers, customRooms);
    }

    public static void render(DrawContext context, TextRenderer font, int screenWidth, int mouseX, int mouseY, boolean customRoomsSelected) {
        int x = left(screenWidth);
        drawTab(context, font, SERVERS_TEXT, x, !customRoomsSelected, mouseX, mouseY);
        drawTab(context, font, CUSTOM_ROOMS_TEXT, x + TAB_W, customRoomsSelected, mouseX, mouseY);
    }

    // 바닐라 탭처럼 고른 탭은 흰 글자에 밑줄, 안 고른 탭은 회색 글자.
    private static void drawTab(DrawContext context, TextRenderer font, Text label, int x, boolean selected, int mouseX, int mouseY) {
        RoomListScreen.drawSprite(context, sprite(selected, hit(x, mouseX, mouseY)), x, TAB_Y, TAB_W, TAB_H);
        context.drawCenteredTextWithShadow(font, label, x + TAB_W / 2, TAB_Y + (TAB_H - 9) / 2, selected ? SELECTED_COLOR : UNSELECTED_COLOR);
        if (selected) {
            int w = Math.min(font.getWidth(label), TAB_W - 4);
            int ux = x + (TAB_W - w) / 2;
            context.fill(ux, TAB_Y + TAB_H - 3, ux + w, TAB_Y + TAB_H - 2, SELECTED_COLOR);
        }
    }
    //?}
}
