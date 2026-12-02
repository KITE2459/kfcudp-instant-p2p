package kfc.udp.client.gui;

import kfc.udp.client.gui.room.RoomListScreen;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.DrawContext;
//?}

/**
 * 직접 그리는 화면(방 목록·탭 줄·팝업·마법사)이 같이 쓰는 그리기 도우미 — 버튼 클릭음, 스프라이트·텍스처·16×16 아이콘·가로 스크롤 막대.
 * 그리는 API 가 1.21.2(RenderLayer)·1.21.6(RenderPipeline)·26.x(blit)에서 바뀌어 버전별로 나뉜다.
 */
public final class GuiDraw {
    private GuiDraw() {
    }

    // 바닐라 버튼 클릭음 — 위젯이 아니라 직접 그린 버튼(차단 x, 팝업 확인/취소 등)은 소리를 안 내서 따로 튼다.
    // 정적 도우미가 1.21.2(ClickableWidget.playClickSound)·26.x(AbstractWidget.playButtonClickSound)에서 생겼고,
    // 그 전은 바닐라 버튼이 하던 대로 직접 재생한다.
    //? if >=26.1 {
    /*public static void playClick() {
        net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(
                net.minecraft.client.Minecraft.getInstance().getSoundManager());
    }
    *///?}
    //? if >=1.21.2 <26.1 {
    public static void playClick() {
        net.minecraft.client.gui.widget.ClickableWidget.playClickSound(
                net.minecraft.client.MinecraftClient.getInstance().getSoundManager());
    }
    //?}
    //? if <1.21.2 {
    /*public static void playClick() {
        net.minecraft.client.MinecraftClient.getInstance().getSoundManager().play(
                net.minecraft.client.sound.PositionedSoundInstance.master(net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
    *///?}

    // 스프라이트 한 장 그리기(ConfirmPopup 버튼 등) — API가 1.21.2·1.21.6·26.x에서 바뀌어 넷으로 나눈다.
    //? if >=26.1 {
    /*public static void drawSprite(GuiGraphicsExtractor context, String sprite, int x, int y, int w, int h) {
        context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(sprite), x, y, w, h);
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*public static void drawSprite(DrawContext context, String sprite, int x, int y, int w, int h) {
        context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, w, h);
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    public static void drawSprite(DrawContext context, String sprite, int x, int y, int w, int h) {
        context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(sprite), x, y, w, h);
    }
    //?}
    //? if <1.21.2 {
    /*public static void drawSprite(DrawContext context, String sprite, int x, int y, int w, int h) {
        context.drawGuiTexture(net.minecraft.util.Identifier.ofVanilla(sprite), x, y, w, h);
    }
    *///?}

    // 텍스처 한 장(texW×texH 를 w×h 에 바둑판으로 — 탭 줄의 머리 구분선·메뉴 바탕) — 그리는 API 가 1.21.2·1.21.6·26.x 에서
    // 바뀌어 넷으로 나눈다(RoomWizardScreen.Gfx 의 구분선 그리기와 같은 호출).
    //? if >=26.1 {
    /*public static void drawTexture(GuiGraphicsExtractor context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(texture), x, y, 0f, 0f, w, h, texW, texH);
    }

    public static void drawIcon16(GuiGraphicsExtractor context, String texture, int x, int y) {
        drawTexture(context, texture, x, y, 16, 16, 16, 16);
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*public static void drawTexture(DrawContext context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(texture), x, y, 0f, 0f, w, h, texW, texH);
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    public static void drawTexture(DrawContext context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.drawTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(texture), x, y, 0f, 0f, w, h, texW, texH);
    }
    //?}
    //? if <1.21.2 {
    /*public static void drawTexture(DrawContext context, String texture, int x, int y, int w, int h, int texW, int texH) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        context.drawTexture(net.minecraft.util.Identifier.ofVanilla(texture), x, y, 0f, 0f, w, h, texW, texH);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }
    *///?}

    // 16×16 텍스처 한 장(아래 줄 [규칙·약관] 버튼의 책 그림 = 바닐라 책 아이템 그림).
    //? if <26.1 {
    public static void drawIcon16(DrawContext context, String texture, int x, int y) {
        drawTexture(context, texture, x, y, 16, 16, 16, 16);
    }
    //?}

    // 가로 스크롤바 — 바닐라 서버 목록의 세로 스크롤바 스프라이트(widget/scroller[_background], 6px 폭 nine-slice)를
    // 6×len 세로로 그린 뒤 시계 방향 90° 돌려 len×6 가로로 눕힌다. 행렬 API가 1.21.6(MatrixStack → Matrix3x2fStack)에서,
    // 스프라이트 API가 1.21.2·1.21.6·26.x에서 바뀌어 넷으로 나눈다. 차단 목록 화면도 같이 쓴다.
    //? if >=26.1 {
    /*public static void drawHScroller(GuiGraphicsExtractor context, String sprite, int x, int y, int len) {
        context.pose().pushMatrix();
        context.pose().translate(x + len, y);
        context.pose().rotate((float) (Math.PI / 2));
        context.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                net.minecraft.resources.Identifier.withDefaultNamespace(sprite), 0, 0, RoomListScreen.SCROLLBAR_W, len);
        context.pose().popMatrix();
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*public static void drawHScroller(DrawContext context, String sprite, int x, int y, int len) {
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x + len, y);
        context.getMatrices().rotate((float) (Math.PI / 2));
        context.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                net.minecraft.util.Identifier.ofVanilla(sprite), 0, 0, RoomListScreen.SCROLLBAR_W, len);
        context.getMatrices().popMatrix();
    }
    *///?}
    //? if >=1.21.2 <1.21.6 {
    public static void drawHScroller(DrawContext context, String sprite, int x, int y, int len) {
        context.getMatrices().push();
        context.getMatrices().translate(x + len, y, 0);
        context.getMatrices().multiply(new org.joml.Quaternionf().rotationZ((float) (Math.PI / 2)));
        context.drawGuiTexture(net.minecraft.client.render.RenderLayer::getGuiTextured,
                net.minecraft.util.Identifier.ofVanilla(sprite), 0, 0, RoomListScreen.SCROLLBAR_W, len);
        context.getMatrices().pop();
    }
    //?}
    //? if <1.21.2 {
    /*public static void drawHScroller(DrawContext context, String sprite, int x, int y, int len) {
        context.getMatrices().push();
        context.getMatrices().translate(x + len, y, 0);
        context.getMatrices().multiply(new org.joml.Quaternionf().rotationZ((float) (Math.PI / 2)));
        context.drawGuiTexture(net.minecraft.util.Identifier.ofVanilla(sprite), 0, 0, RoomListScreen.SCROLLBAR_W, len);
        context.getMatrices().pop();
    }
    *///?}
}
