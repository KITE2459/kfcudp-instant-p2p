package kfc.udp.client.gui.update;
import kfc.udp.client.gui.Gfx;

import kfc.udp.client.gui.room.RoomWizardScreen;
import kfc.udp.core.update.ModUpdater;

//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
//?}

import java.util.function.ToIntFunction;

/**
 * 업데이트를 다 받은 뒤 뜨는 "n초 후 종료합니다" 화면 — 큰 숫자 3·2·1 을 세고, 0 이 되면 게임을 끝낸다(jar 는 끝날 때 ModUpdater 가 바꾼다).
 * 게임을 다시 켜는 건 사용자가 한다 — 런처마다 다시 켜는 방법이 달라 자동으로는 하지 않는다. Esc 로 취소하면 끝내지 않고, 업데이트는 다음에 게임을 끌 때 적용된다.
 * <p>
 * 큰 숫자는 글꼴을 키우지 않고 5x7 점 그림을 네모로 그린다 — 행렬 확대 API 가 버전마다 달라서(1.21.6 에서 바뀜) 네모(fill)만 쓰면 모든 버전에서 같은 코드다.
 */
public final class RestartCountdownScreen extends Screen {

    private static final int SECONDS = 3, BLOCK = 8, DIM = 0xE0000000, YELLOW = 0xFFFFFF55, WHITE = 0xFFFFFFFF, GRAY = 0xFFA0A0A0;
    /** 카운트다운이 셀 수 있는 숫자 — SECONDS 이하만 쓴다. */
    private static final String[][] DIGITS = {
            {}, // 0 은 쓰지 않는다
            {"00100", "01100", "00100", "00100", "00100", "00100", "01110"},
            {"01110", "10001", "00001", "00010", "00100", "01000", "11111"},
            {"11110", "00001", "00001", "01110", "00001", "00001", "11110"},
    };

    private long startMs;
    private boolean fired;

    public RestartCountdownScreen() {
        //? if >=26.1 {
        /*super(Component.translatable("instant-p2p.update.title"));
        *///?} else {
        super(Text.translatable("instant-p2p.update.title"));
        //?}
    }

    @Override
    public void tick() {
        super.tick();
        // 첫 프레임을 그린 때부터 센다 — 화면이 뜨는 사이의 지연이 숫자를 깎지 않게
        if (this.fired || this.startMs == 0 || System.currentTimeMillis() - this.startMs < SECONDS * 1000L) return;
        this.fired = true;
        //? if >=26.1 {
        /*Minecraft.getInstance().stop();
        *///?} else {
        MinecraftClient.getInstance().scheduleStop();
        //?}
    }

    private void drawAll(Gfx g, ToIntFunction<String> width) {
        long now = System.currentTimeMillis();
        if (this.startMs == 0) this.startMs = now;
        long left = Math.max(0, SECONDS * 1000L - (now - this.startMs));
        int n = (int) Math.max(1, Math.min(SECONDS, (left + 999) / 1000));
        g.fill(0, 0, this.width, this.height, DIM);

        int cx = this.width / 2;
        int digitW = 5 * BLOCK, digitH = 7 * BLOCK;
        int y = this.height / 2 - digitH / 2 - 36;
        String head = this.fired ? tr("instant-p2p.update.restart.now") : tr("instant-p2p.update.restart.seconds", n);
        g.text(head, cx - width.applyAsInt(head) / 2, y, WHITE);
        y += 24;
        if (!this.fired) {
            String[] rows = DIGITS[n];
            int x0 = cx - digitW / 2;
            for (int r = 0; r < rows.length; r++) {
                for (int c = 0; c < rows[r].length(); c++) {
                    if (rows[r].charAt(c) == '1') g.fill(x0 + c * BLOCK, y + r * BLOCK, x0 + (c + 1) * BLOCK, y + (r + 1) * BLOCK, YELLOW);
                }
            }
        }
        y += digitH + 16;
        String ver = tr("instant-p2p.update.restart.version");
        g.text(ver, cx - width.applyAsInt(ver) / 2, y, WHITE);
        String hint = tr("instant-p2p.update.restart.hint");
        g.text(hint, cx - width.applyAsInt(hint) / 2, y + 14, GRAY);
    }

    //? if >=26.1 {
    /*private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    //? if >=26.4 {
    /^@Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX(), mouseY = context.mouseY();
        float deltaTicks = context.partialTicks();
        super.extractRenderState(context);
    ^///?} else {
    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
        super.extractRenderState(context, mouseX, mouseY, deltaTicks);
    //?}
        this.drawAll(new Gfx(context, this.font, false), this.font::width);
    }
    *///?} else {
    private static String tr(String key, Object... args) {
        return Text.translatable(key, args).getString();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        this.drawAll(new Gfx(context, this.textRenderer, false), this.textRenderer::getWidth);
    }
    //?}
}
