package kfc.udp.client.gui;

/** GUI 텍스처를 그리는 파이프라인 상수 — 26.x 안에서도 형이 바뀌어(26.3 renderpearl, 26.4 GuiPipeline) 한 곳에서만 나눈다. 26.x 전용이라 1.21.x 에는 비어 있다. */
public final class GuiPipe {
    private GuiPipe() {}

    //? if >=26.4 {
    /*public static final net.minecraft.client.gui.GuiPipeline TEX = net.minecraft.client.gui.GuiPipeline.TEXTURED;
    *///?} else if >=26.3 {
    /*public static final com.mojang.renderpearl.api.pipeline.RenderPipeline TEX = net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
    *///?} else if >=26.1 {
    /*public static final com.mojang.blaze3d.pipeline.RenderPipeline TEX = net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
    *///?}
}
