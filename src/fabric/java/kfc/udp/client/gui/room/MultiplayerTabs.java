package kfc.udp.client.gui.room;
import kfc.udp.client.gui.GuiDraw;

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
 * 멀티플레이 화면 맨 위의 [커스텀 방 | 서버 목록] 탭 줄 — 커스텀 방이 먼저 보이게 왼쪽에 두고, 타이틀에서 [멀티플레이]를 누르면 커스텀 방 탭부터 연다(KfcudpClient, 2026-11-22). 커스텀 방은 멀티플레이 안의 기능이라(개발자 의도),
 * 바닐라 멀티플레이 화면과 방 목록 화면(RoomListScreen)이 같은 자리에 같은 탭을 그려 한 화면의 두 탭처럼 보이게 한다.
 * <p>
 * 바닐라 탭 부품(TabButton·TabManager·Tab)은 쓰지 않는다 — Tab 인터페이스 메서드가 1.21.9·26.1·26.3에서 바뀌고
 * 26.3에선 TabButton이 추상 클래스가 돼서 버전마다 따로 구현해야 한다. 그래서 바닐라 탭 스프라이트(widget/tab*)를
 * 직접 그리고, 클릭은 같은 자리의 투명 버튼이 받는다(방 목록 칸과 같은 방식). 버튼 글자는 비워 둔다 —
 * alpha 0이어도 글자는 불투명하게 그려지는 버전이 있어서.
 * <p>
 * 자리·크기·그림은 세계 만들기 화면의 바닐라 탭 줄(1.21.x TabNavigationWidget, 26.3 MenuTabBar — 전 버전 같은 값)을
 * 그대로 따른다: 맨 위(y=0) 높이 24, 탭 폭 = (min(화면 폭, 400) - 28) / 탭 수를 짝수로 올림, 가운데 정렬(짝수로 올림),
 * 아래 끝 2px에 머리 구분선, 고른 탭은 안쪽에 메뉴 바탕을 깔고 글자 아래 밑줄, 안 고른 탭 글자는 3px 아래.
 * 바닐라 서버 목록도 이 아래 끝(BOTTOM)부터 시작하게 옮긴다(KfcudpClient) — 두 탭 화면의 구분선이 같은 줄에 온다.
 */
public final class MultiplayerTabs {
    public static final int TAB_Y = 0;
    public static final int TAB_H = 24;
    public static final int BOTTOM = TAB_Y + TAB_H;
    private static final int TAB_COUNT = 2;

    private static final String HEADER_SEPARATOR = "textures/gui/header_separator.png";
    private static final String MENU_BACKGROUND = "textures/gui/menu_background.png";
    /** 바닐라 탭 글자색 — 쓸 수 있는 탭은 고른 것이든 아니든 흰색(-1). */
    private static final int LABEL_COLOR = 0xFFFFFFFF;

    private MultiplayerTabs() {
    }

    /** 바닐라 MathHelper.roundUpToMultiple(v, 2)(26.x Mth.roundToward) — 음수가 아닌 값만 들어온다. */
    private static int roundUpToEven(int v) {
        return (v + 1) / 2 * 2;
    }

    private static int tabW(int screenWidth) {
        return roundUpToEven((Math.min(400, screenWidth) - 28) / TAB_COUNT);
    }

    private static int left(int screenWidth) {
        return roundUpToEven((screenWidth - tabW(screenWidth) * TAB_COUNT) / 2);
    }

    /** {@code i} 번째 탭(0 = 왼쪽)의 왼쪽 x 와 폭 — 직접 클릭을 판정하는 화면(약관 화면)이 쓴다. */
    public static int tabX(int screenWidth, int i) {
        return left(screenWidth) + i * tabW(screenWidth);
    }

    public static int tabWidth(int screenWidth) {
        return tabW(screenWidth);
    }

    private static boolean hit(int x, int w, int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + w && mouseY >= TAB_Y && mouseY < TAB_Y + TAB_H;
    }

    private static String sprite(boolean selected, boolean hovered) {
        if (selected) return hovered ? "widget/tab_selected_highlighted" : "widget/tab_selected";
        return hovered ? "widget/tab_highlighted" : "widget/tab";
    }

    /** 바닐라 탭 글자 자리(drawScrollableText): 글자 칸 위쪽이 고른 탭은 0, 안 고른 탭은 3 내려가고 그 칸의 세로 가운데. */
    private static int labelY(boolean selected) {
        return (TAB_Y + (selected ? 0 : 3) + TAB_Y + TAB_H - 9) / 2 + 1;
    }

    //? if >=26.1 {
    /*private static final Component SERVERS_TEXT = Component.translatable("instant-p2p.tabs.servers");
    private static final Component CUSTOM_ROOMS_TEXT = Component.translatable("instant-p2p.tabs.custom_rooms");

    // 클릭 판정용 투명 버튼 두 개(왼쪽 커스텀 방, 오른쪽 서버 목록 — 목록 순서도 같아 키보드 Tab 도 왼쪽부터 간다). 그림은 render가 그린다.
    public static List<Button> buttons(int screenWidth, Runnable onServers, Runnable onCustomRooms) {
        int x = left(screenWidth), w = tabW(screenWidth);
        Button servers = Button.builder(Component.empty(), b -> onServers.run()).bounds(x + w, TAB_Y, w, TAB_H).build();
        Button customRooms = Button.builder(Component.empty(), b -> onCustomRooms.run()).bounds(x, TAB_Y, w, TAB_H).build();
        servers.setAlpha(0.0F);
        customRooms.setAlpha(0.0F);
        return List.of(customRooms, servers);
    }

    // 구분선은 화면 폭 전체에 깔고 탭이 그 위를 덮는다 — 바닐라 서버 목록도 같은 줄에 전체 폭 구분선을 그리므로
    // 두 탭 화면이 똑같이 보인다(바닐라 탭 줄은 탭 양옆에만 그리지만 탭 그림이 그 자리를 덮어 결과는 같다).
    public static void render(GuiGraphicsExtractor context, Font font, int screenWidth, int mouseX, int mouseY, boolean customRoomsSelected) {
        render(context, font, screenWidth, mouseX, mouseY, CUSTOM_ROOMS_TEXT, SERVERS_TEXT, customRoomsSelected);
    }

    // 같은 모양의 탭 두 개를 다른 글자로 — 약관 화면의 [규칙·약관 | 업데이트 내역].
    public static void render(GuiGraphicsExtractor context, Font font, int screenWidth, int mouseX, int mouseY, Component leftLabel, Component rightLabel, boolean leftSelected) {
        int x = left(screenWidth), w = tabW(screenWidth);
        GuiDraw.drawTexture(context, HEADER_SEPARATOR, 0, TAB_Y + TAB_H - 2, screenWidth, 2, 32, 2);
        drawTab(context, font, leftLabel, x, w, leftSelected, mouseX, mouseY);
        drawTab(context, font, rightLabel, x + w, w, !leftSelected, mouseX, mouseY);
    }

    private static void drawTab(GuiGraphicsExtractor context, Font font, Component label, int x, int w, boolean selected, int mouseX, int mouseY) {
        GuiDraw.drawSprite(context, sprite(selected, hit(x, w, mouseX, mouseY)), x, TAB_Y, w, TAB_H);
        if (selected) {
            GuiDraw.drawTexture(context, MENU_BACKGROUND, x + 2, TAB_Y + 2, w - 4, TAB_H - 2, 32, 32);
            int uw = Math.min(font.width(label), w - 4);
            int ux = x + (w - uw) / 2;
            context.fill(ux, TAB_Y + TAB_H - 2, ux + uw, TAB_Y + TAB_H - 1, LABEL_COLOR);
        }
        context.centeredText(font, label, x + w / 2, labelY(selected), LABEL_COLOR);
    }
    *///?} else {
    private static final Text SERVERS_TEXT = Text.translatable("instant-p2p.tabs.servers");
    private static final Text CUSTOM_ROOMS_TEXT = Text.translatable("instant-p2p.tabs.custom_rooms");

    // 클릭 판정용 투명 버튼 두 개(왼쪽 커스텀 방, 오른쪽 서버 목록 — 목록 순서도 같아 키보드 Tab 도 왼쪽부터 간다). 그림은 render가 그린다.
    public static List<ButtonWidget> buttons(int screenWidth, Runnable onServers, Runnable onCustomRooms) {
        int x = left(screenWidth), w = tabW(screenWidth);
        ButtonWidget servers = ButtonWidget.builder(Text.empty(), b -> onServers.run()).dimensions(x + w, TAB_Y, w, TAB_H).build();
        ButtonWidget customRooms = ButtonWidget.builder(Text.empty(), b -> onCustomRooms.run()).dimensions(x, TAB_Y, w, TAB_H).build();
        servers.setAlpha(0.0F);
        customRooms.setAlpha(0.0F);
        return List.of(customRooms, servers);
    }

    // 구분선을 화면 폭 전체에 까는 이유는 26.1 분기 주석 참고.
    public static void render(DrawContext context, TextRenderer font, int screenWidth, int mouseX, int mouseY, boolean customRoomsSelected) {
        render(context, font, screenWidth, mouseX, mouseY, CUSTOM_ROOMS_TEXT, SERVERS_TEXT, customRoomsSelected);
    }

    public static void render(DrawContext context, TextRenderer font, int screenWidth, int mouseX, int mouseY, Text leftLabel, Text rightLabel, boolean leftSelected) {
        int x = left(screenWidth), w = tabW(screenWidth);
        GuiDraw.drawTexture(context, HEADER_SEPARATOR, 0, TAB_Y + TAB_H - 2, screenWidth, 2, 32, 2);
        drawTab(context, font, leftLabel, x, w, leftSelected, mouseX, mouseY);
        drawTab(context, font, rightLabel, x + w, w, !leftSelected, mouseX, mouseY);
    }

    private static void drawTab(DrawContext context, TextRenderer font, Text label, int x, int w, boolean selected, int mouseX, int mouseY) {
        GuiDraw.drawSprite(context, sprite(selected, hit(x, w, mouseX, mouseY)), x, TAB_Y, w, TAB_H);
        if (selected) {
            GuiDraw.drawTexture(context, MENU_BACKGROUND, x + 2, TAB_Y + 2, w - 4, TAB_H - 2, 32, 32);
            int uw = Math.min(font.getWidth(label), w - 4);
            int ux = x + (w - uw) / 2;
            context.fill(ux, TAB_Y + TAB_H - 2, ux + uw, TAB_Y + TAB_H - 1, LABEL_COLOR);
        }
        context.drawCenteredTextWithShadow(font, label, x + w / 2, labelY(selected), LABEL_COLOR);
    }
    //?}
}
