package kfc.udp.client.gui;

/** 위젯 보이기 — 26.4 에서 {@code visible} 필드가 protected 가 되고 접근자가 생겼다. 한 곳에서만 나눈다. */
public final class WidgetVis {
    private WidgetVis() {}

    //? if >=26.4 {
    /*public static void visible(net.minecraft.client.gui.components.AbstractWidget w, boolean v) { w.setVisible(v); }

    public static boolean visible(net.minecraft.client.gui.components.AbstractWidget w) { return w.isVisible(); }
    *///?} else if >=26.1 {
    /*public static void visible(net.minecraft.client.gui.components.AbstractWidget w, boolean v) { w.visible = v; }

    public static boolean visible(net.minecraft.client.gui.components.AbstractWidget w) { return w.visible; }
    *///?} else {
    public static void visible(net.minecraft.client.gui.widget.ClickableWidget w, boolean v) { w.visible = v; }

    public static boolean visible(net.minecraft.client.gui.widget.ClickableWidget w) { return w.visible; }
    //?}
}
