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
        context.blitSprite(kfc.udp.client.gui.GuiPipe.TEX,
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
    // 바뀌어 넷으로 나눈다(Gfx 의 구분선 그리기와 같은 호출).
    //? if >=26.1 {
    /*public static void drawTexture(GuiGraphicsExtractor context, String texture, int x, int y, int w, int h, int texW, int texH) {
        context.blit(kfc.udp.client.gui.GuiPipe.TEX,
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
        context.blitSprite(kfc.udp.client.gui.GuiPipe.TEX,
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

    // 버튼 안에 🔑 를 크게 그린다 — 게임 글꼴(유니폰트)의 열쇠는 16px 칸의 왼쪽 위에 7.5×3.7px 로 작게 앉아 있어(실측), 행렬로 KEY_SCALE 배 키워
    // 그림 가운데(KEY_CX, KEY_CY)가 버튼(size 정사각) 가운데에 오게 놓는다. 1.8배면 가로 약 13.5px 로 버튼 끝에서 3px 남짓 떨어지고, 눈에 가운데로 보이게 1px 위로 올린다.
    // 행렬 API 가 1.21.6(MatrixStack → Matrix3x2fStack)에서, 글자 API 가 26.x 에서 바뀌어 셋으로 나눈다. 눌릴 수 없으면 바닐라 비활성 글자색.
    private static final float KEY_SCALE = 1.8F, KEY_CX = 3.75F, KEY_CY = 3.65F;
    private static final String KEY = "\uD83D\uDD11";
    //? if >=26.1 {
    /*public static void drawKeyIcon(GuiGraphicsExtractor context, int x, int y, int size, boolean active) {
        float offX = size / 2f - KEY_SCALE * KEY_CX, offY = size / 2f - KEY_SCALE * KEY_CY - 1f;
        context.pose().pushMatrix();
        context.pose().translate(x + offX, y + offY);
        context.pose().scale(KEY_SCALE, KEY_SCALE);
        context.text(net.minecraft.client.Minecraft.getInstance().font, KEY, 0, 0, active ? 0xFFFFFFFF : 0xFFA0A0A0, false);
        context.pose().popMatrix();
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*public static void drawKeyIcon(DrawContext context, int x, int y, int size, boolean active) {
        float offX = size / 2f - KEY_SCALE * KEY_CX, offY = size / 2f - KEY_SCALE * KEY_CY - 1f;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x + offX, y + offY);
        context.getMatrices().scale(KEY_SCALE, KEY_SCALE);
        context.drawText(net.minecraft.client.MinecraftClient.getInstance().textRenderer, KEY, 0, 0, active ? 0xFFFFFFFF : 0xFFA0A0A0, false);
        context.getMatrices().popMatrix();
    }
    *///?}
    //? if <1.21.6 {
    public static void drawKeyIcon(DrawContext context, int x, int y, int size, boolean active) {
        float offX = size / 2f - KEY_SCALE * KEY_CX, offY = size / 2f - KEY_SCALE * KEY_CY - 1f;
        context.getMatrices().push();
        context.getMatrices().translate(x + offX, y + offY, 0);
        context.getMatrices().scale(KEY_SCALE, KEY_SCALE, 1f);
        context.drawText(net.minecraft.client.MinecraftClient.getInstance().textRenderer, KEY, 0, 0, active ? 0xFFFFFFFF : 0xFFA0A0A0, false);
        context.getMatrices().pop();
    }
    //?}

    // 버튼 안에 이모지 하나를 키워 그린다 — 바닐라 버튼 글자가 놓이는 자리(가로 가운데, 세로 가운데 -4)를 그림 가운데로 삼아 그 점을 버튼 가운데에 두고 scale 배 키운다.
    // 행렬 API 분기는 drawKeyIcon 과 같다.
    //? if >=26.1 {
    /*public static void drawGlyphIcon(GuiGraphicsExtractor context, String glyph, int x, int y, int size, boolean active, float scale) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        context.pose().pushMatrix();
        context.pose().translate(x + size / 2f, y + size / 2f);
        context.pose().scale(scale, scale);
        context.pose().translate(-font.width(glyph) / 2f, -4f);
        context.text(font, glyph, 0, 0, active ? 0xFFFFFFFF : 0xFFA0A0A0, false);
        context.pose().popMatrix();
    }
    *///?}
    //? if >=1.21.6 <26.1 {
    /*public static void drawGlyphIcon(DrawContext context, String glyph, int x, int y, int size, boolean active, float scale) {
        var font = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x + size / 2f, y + size / 2f);
        context.getMatrices().scale(scale, scale);
        context.getMatrices().translate(-font.getWidth(glyph) / 2f, -4f);
        context.drawText(font, glyph, 0, 0, active ? 0xFFFFFFFF : 0xFFA0A0A0, false);
        context.getMatrices().popMatrix();
    }
    *///?}
    //? if <1.21.6 {
    public static void drawGlyphIcon(DrawContext context, String glyph, int x, int y, int size, boolean active, float scale) {
        var font = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
        context.getMatrices().push();
        context.getMatrices().translate(x + size / 2f, y + size / 2f, 0);
        context.getMatrices().scale(scale, scale, 1f);
        context.getMatrices().translate(-font.getWidth(glyph) / 2f, -4f, 0);
        context.drawText(font, glyph, 0, 0, active ? 0xFFFFFFFF : 0xFFA0A0A0, false);
        context.getMatrices().pop();
    }
    //?}
}
