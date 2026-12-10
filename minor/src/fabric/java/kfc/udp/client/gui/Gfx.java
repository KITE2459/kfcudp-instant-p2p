package kfc.udp.client.gui;

//? if >=26.1 {
/*import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
//?}

/**
 * 직접 그리는 화면(방 만들기 마법사·약관·릴리스 노트·재시작 안내·스트리머 목록)이 같이 쓰는 그리기 상자 — 그리기 컨텍스트와 글꼴을 한 번 감싸서
 * 글자·채우기·스프라이트·스크롤 영역·바닐라 목록 바탕을 버전 상관없이 같은 이름으로 부른다. 그리는 API 가 버전마다 달라 버전별로 나뉜다.
 */
//? if >=26.1 {
/*public final class Gfx {
    private final GuiGraphicsExtractor ctx;
    private final Font font;
    private final boolean inWorld;

    public Gfx(GuiGraphicsExtractor ctx, Font font, boolean inWorld) {
        this.ctx = ctx;
        this.font = font;
        this.inWorld = inWorld;
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        this.ctx.fill(x1, y1, x2, y2, color);
    }

    public void text(String s, int x, int y, int color) {
        this.ctx.text(this.font, s, x, y, color);
    }

    public void textFlat(String s, int x, int y, int color) {
        this.ctx.text(this.font, s, x, y, color, false);
    }

    public int width(String s) {
        return this.font.width(s);
    }

    public String trim(String s, int w) {
        return this.font.plainSubstrByWidth(s, Math.max(0, w));
    }

    public void sprite(String id, int x, int y, int w, int h) {
        GuiDraw.drawSprite(this.ctx, id, x, y, w, h);
    }

    // 바닐라 목록 화면(옵션·서버 목록)과 같은 본문 바탕 — 목록 배경 텍스처(스크롤을 따라 같이 움직임)와 위아래 구분선.
    // 월드 안이면 바닐라처럼 inworld_* 텍스처를 쓴다.
    public void menuList(int x1, int y1, int x2, int y2, int scroll) {
        Screen.extractMenuBackgroundTexture(this.ctx, net.minecraft.resources.Identifier.withDefaultNamespace(this.inWorld
                ? "textures/gui/inworld_menu_list_background.png" : "textures/gui/menu_list_background.png"),
                x1, y1, 0f, scroll, x2 - x1, y2 - y1);
        this.ctx.blit(kfc.udp.client.gui.GuiPipe.TEX,
                this.inWorld ? net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/inworld_header_separator.png") : net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/header_separator.png"), x1, y1 - 2, 0f, 0f, x2 - x1, 2, 32, 2);
        this.ctx.blit(kfc.udp.client.gui.GuiPipe.TEX,
                this.inWorld ? net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/inworld_footer_separator.png") : net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/footer_separator.png"), x1, y2, 0f, 0f, x2 - x1, 2, 32, 2);
    }

    public void scissor(int x1, int y1, int x2, int y2) {
        this.ctx.enableScissor(x1, y1, x2, y2);
    }

    public void unscissor() {
        this.ctx.disableScissor();
    }

    // 위 레이어로 — 드롭다운이 입력란 글자보다 확실히 위에 오게(ConfirmPopup 과 같은 방식).
    public void raise() {
        this.ctx.nextStratum();
    }

    public void lower() {
    }
}
*///?} else {
public final class Gfx {
    private final DrawContext ctx;
    private final TextRenderer font;
    private final boolean inWorld;

    public Gfx(DrawContext ctx, TextRenderer font, boolean inWorld) {
        this.ctx = ctx;
        this.font = font;
        this.inWorld = inWorld;
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        this.ctx.fill(x1, y1, x2, y2, color);
    }

    public void text(String s, int x, int y, int color) {
        this.ctx.drawTextWithShadow(this.font, s, x, y, color);
    }

    public void textFlat(String s, int x, int y, int color) {
        this.ctx.drawText(this.font, s, x, y, color, false);
    }

    public int width(String s) {
        return this.font.getWidth(s);
    }

    public String trim(String s, int w) {
        return this.font.trimToWidth(s, Math.max(0, w));
    }

    public void sprite(String id, int x, int y, int w, int h) {
        GuiDraw.drawSprite(this.ctx, id, x, y, w, h);
    }

    // 바닐라 목록 화면(옵션·서버 목록)과 같은 본문 바탕 — 목록 배경 텍스처(스크롤을 따라 같이 움직임)와 위아래 구분선.
    // 월드 안이면 바닐라처럼 inworld_* 텍스처를 쓴다.
    public void menuList(int x1, int y1, int x2, int y2, int scroll) {
        Screen.renderBackgroundTexture(this.ctx, net.minecraft.util.Identifier.ofVanilla(this.inWorld
                ? "textures/gui/inworld_menu_list_background.png" : "textures/gui/menu_list_background.png"),
                x1, y1, 0f, scroll, x2 - x1, y2 - y1);
        this.separator(this.inWorld ? Screen.INWORLD_HEADER_SEPARATOR_TEXTURE : Screen.HEADER_SEPARATOR_TEXTURE, x1, y1 - 2, x2 - x1);
        this.separator(this.inWorld ? Screen.INWORLD_FOOTER_SEPARATOR_TEXTURE : Screen.FOOTER_SEPARATOR_TEXTURE, x1, y2, x2 - x1);
    }

    // 32x2 구분선 텍스처를 가로로 이어 그린다(바닐라 목록과 같은 호출) — 그리는 API 가 1.21.2·1.21.6 에서 바뀌었다.
    private void separator(net.minecraft.util.Identifier id, int x, int y, int w) {
        //? if >=1.21.6 {
        /*this.ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, 2, 32, 2);
        *///?}
        //? if >=1.21.2 <1.21.6 {
        this.ctx.drawTexture(net.minecraft.client.render.RenderLayer::getGuiTextured, id, x, y, 0f, 0f, w, 2, 32, 2);
        //?}
        //? if <1.21.2 {
        /*com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        this.ctx.drawTexture(id, x, y, 0f, 0f, w, 2, 32, 2);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        *///?}
    }

    public void scissor(int x1, int y1, int x2, int y2) {
        this.ctx.enableScissor(x1, y1, x2, y2);
    }

    public void unscissor() {
        this.ctx.disableScissor();
    }

    // 위 레이어로 — 드롭다운이 입력란 글자보다 확실히 위에 오게. 1.21.6~ createNewRootLayer, 그 전은 즉시 그리기라
    // 툴팁처럼 z 를 400 앞으로 민다(ConfirmPopup 과 같다).
    public void raise() {
        //? if >=1.21.6 {
        /*this.ctx.createNewRootLayer();
        *///?} else {
        this.ctx.draw();
        this.ctx.getMatrices().push();
        this.ctx.getMatrices().translate(0f, 0f, 400f);
        //?}
    }

    public void lower() {
        //? if <1.21.6 {
        this.ctx.getMatrices().pop();
        //?}
    }
}
//?}
