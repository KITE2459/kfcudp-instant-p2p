package kfc.udp.client.gui.update;
import kfc.udp.client.gui.GuiDraw;

import kfc.udp.core.signaling.ModVersionCheck;
import kfc.udp.core.update.UpdateManifest;

//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
*///?} else {
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextIconButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
//?}

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 타이틀 화면 좌측 하단의 "새 버전" 버튼 — 서명이 확인된 새 버전이 있을 때만 모드 로고에 빨간 "!" 배지가 붙은 아이콘 버튼이 뜬다.
 * 누르면 방 목록 배너와 같은 업데이트 로그 화면(ReleaseNotesScreen.openOffer)이 열리고, 거기서 [업데이트]를 누르는 흐름은 같다.
 * 이미 받아 둔 경우(다시 시작하면 적용)에는 알릴 게 없어 달지 않는다(조건은 ModVersionCheck.updatePending).
 * <p>
 * 버튼 그림은 모드 로고(textures/gui/sprites/update.png), 그 위의 "!" 는 바닐라의 새 알림 배지(icon/unseen_notification)를 화면 그리기가
 * 끝난 뒤 얹는다. 바닐라 아이콘 버튼 부품(1.21.x TextIconButtonWidget, 26.x SpriteIconButton)을 쓴다.
 */
public final class UpdateTitleButton {

    private static final String SPRITE = "update";
    private static final int SIZE = 20, ICON = 16, MARGIN = 4;
    /** 아래에서 이만큼 위 — 바닐라 버전 글자(맨 아래 한 줄)와 모드 메뉴가 덧붙이는 "모드 N개" 줄 위로 올린다. */
    private static final int BOTTOM_GAP = 42;
    /** 바닐라 "새 알림" 배지(빨간 네모에 노란 "!", Realms·뉴스 아이콘에 붙는 것) — 모드가 그림을 복사하지 않고 게임의 것을 그대로 쓴다. */
    private static final String BADGE = "icon/unseen_notification";
    private static final int BADGE_SIZE = 10;
    /** 화면마다 가장 최근에 등록한 그리기 콜백의 표 — Fabric 은 화면이 다시 초기화되면 등록한 콜백을 지우므로 매번 새로 등록하고, 가장 최근 것만 그리게 한다. */
    private static final Map<Screen, Object> HOOK_TOKENS = new WeakHashMap<>();

    private UpdateTitleButton() {}

    //? if >=26.1 {
    /*private static final Map<Screen, AbstractWidget> ADDED = new WeakHashMap<>();

    // 타이틀 화면에 버튼을 단다(이미 단 게 있으면 먼저 지운다). 달 게 없으면 아무것도 하지 않는다.
    public static void addTo(Screen title) {
        List<AbstractWidget> widgets = Screens.getWidgets(title);
        AbstractWidget prev = ADDED.get(title);
        if (prev != null) widgets.remove(prev);
        addTo(title, widgets::add);
    }

    // 직접 만든 화면(방 목록)용 — init 안에서 화면 자신의 addRenderableWidget 으로 단다. 화면을 다시 짜면 위젯이 지워지므로 따로 지우지 않는다.
    public static void addTo(Screen screen, java.util.function.Consumer<AbstractWidget> add) {
        hook(screen);
        ADDED.remove(screen);
        UpdateManifest update = ModVersionCheck.update();
        if (update == null || !ModVersionCheck.updatePending()) return;
        Component label = Component.translatable("instant-p2p.room_list.update_banner_install", update.version());
        SpriteIconButton button = SpriteIconButton.builder(label, b -> ReleaseNotesScreen.openOffer(screen, update), true)
                .width(SIZE).sprite(Identifier.fromNamespaceAndPath("instant-p2p", SPRITE), ICON, ICON).build();
        button.setTooltip(Tooltip.create(label));
        button.setPosition(MARGIN, screen.height - BOTTOM_GAP);
        add.accept(button);
        ADDED.put(screen, button);
    }

    // 버튼 위에 배지를 얹는 그리기 콜백 — 등록할 때마다 표를 새로 끊어 가장 최근 것만 그리게 하고(겹쳐 그리지 않게), 버튼이 있을 때만 그린다.
    private static void hook(Screen title) {
        Object token = new Object();
        HOOK_TOKENS.put(title, token);
        kfc.udp.client.gui.ScreenHooks.afterDraw(title, (s, context, mouseX, mouseY) -> {
            AbstractWidget b = ADDED.get(s);
            if (b != null && HOOK_TOKENS.get(s) == token) kfc.udp.client.gui.GuiDraw.drawSprite(context, BADGE, b.getX() + SIZE - 7, b.getY() - 3, BADGE_SIZE, BADGE_SIZE);
        });
    }
    *///?} else {
    private static final Map<Screen, ClickableWidget> ADDED = new WeakHashMap<>();

    /** 타이틀 화면에 버튼을 단다(이미 단 게 있으면 먼저 지운다). 달 게 없으면 아무것도 하지 않는다. */
    public static void addTo(Screen title) {
        List<ClickableWidget> widgets = Screens.getButtons(title);
        ClickableWidget prev = ADDED.get(title);
        if (prev != null) widgets.remove(prev);
        addTo(title, widgets::add);
    }

    /** 직접 만든 화면(방 목록)용 — init 안에서 화면 자신의 addDrawableChild 로 단다. 화면을 다시 짜면 위젯이 지워지므로 따로 지우지 않는다. */
    public static void addTo(Screen screen, java.util.function.Consumer<ClickableWidget> add) {
        hook(screen);
        ADDED.remove(screen);
        UpdateManifest update = ModVersionCheck.update();
        if (update == null || !ModVersionCheck.updatePending()) return;
        Text label = Text.translatable("instant-p2p.room_list.update_banner_install", update.version());
        TextIconButtonWidget button = TextIconButtonWidget.builder(label, b -> ReleaseNotesScreen.openOffer(screen, update), true)
                .width(SIZE).texture(Identifier.of("instant-p2p", SPRITE), ICON, ICON).build();
        button.setTooltip(Tooltip.of(label));
        button.setPosition(MARGIN, screen.height - BOTTOM_GAP);
        add.accept(button);
        ADDED.put(screen, button);
    }

    // 버튼 위에 배지를 얹는 그리기 콜백 — 등록할 때마다 표를 새로 끊어 가장 최근 것만 그리게 하고(겹쳐 그리지 않게), 버튼이 있을 때만 그린다.
    private static void hook(Screen title) {
        Object token = new Object();
        HOOK_TOKENS.put(title, token);
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(title).register((s, context, mouseX, mouseY, delta) -> {
            ClickableWidget b = ADDED.get(s);
            if (b != null && HOOK_TOKENS.get(s) == token) kfc.udp.client.gui.GuiDraw.drawSprite(context, BADGE, b.getX() + SIZE - 7, b.getY() - 3, BADGE_SIZE, BADGE_SIZE);
        });
    }
    //?}
}
