package kfc.udp.client.gui;

/** 화면 그리기 뒤 콜백 — Fabric API 가 26.4 에서 마우스 위치·부분 틱 인자를 없애(그리기 도구가 갖고 있다) 시그니처가 갈라져 여기서만 나눈다. 26.x 전용. */
public final class ScreenHooks {
    private ScreenHooks() {}

    //? if >=26.1 {
    /*public interface Draw { void draw(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.gui.GuiGraphicsExtractor context, int mouseX, int mouseY); }
    *///?}

    //? if >=26.4 {
    /*public static void afterDraw(net.minecraft.client.gui.screens.Screen screen, Draw draw) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, context) -> draw.draw(s, context, context.mouseX(), context.mouseY()));
    }
    *///?} else if >=26.1 {
    /*public static void afterDraw(net.minecraft.client.gui.screens.Screen screen, Draw draw) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, context, mouseX, mouseY, delta) -> draw.draw(s, context, mouseX, mouseY));
    }
    *///?}
}
