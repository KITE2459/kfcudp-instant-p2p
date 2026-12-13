// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.client.screen.v1;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}
import net.minecraft.client.gui.screens.Screen;

import java.util.Map;
import java.util.WeakHashMap;

public final class ScreenEvents {
    public static final Event<AfterInit> AFTER_INIT = new Event<>();
    private static final Map<Screen, Event<AfterExtract>> AFTER_EXTRACT = new WeakHashMap<>();

    private ScreenEvents() {}

    /** 화면마다 따로 쌓이는 그리기 뒤 콜백(그 화면이 사라지면 같이 사라진다). 26.x 는 afterExtract, 1.21.x 는 afterRender 라는 이름이다. */
    public static synchronized Event<AfterExtract> afterExtract(Screen screen) {
        return AFTER_EXTRACT.computeIfAbsent(screen, s -> new Event<>());
    }

    public static synchronized Event<AfterExtract> existingAfterExtract(Screen screen) {
        return AFTER_EXTRACT.get(screen);
    }

    public interface AfterInit { void afterInit(Minecraft client, Screen screen, int scaledWidth, int scaledHeight); }

    //? if >=26.4 {
    /*public interface AfterExtract { void afterExtract(Screen screen, GuiGraphicsExtractor context); }
    *///?} elif >=26.1 {
    /*public interface AfterExtract { void afterExtract(Screen screen, GuiGraphicsExtractor context, int mouseX, int mouseY, float tickDelta); }
    *///?} else {
    public interface AfterExtract { void afterRender(Screen screen, GuiGraphics context, int mouseX, int mouseY, float tickDelta); }

    /** 1.21.x 의 Fabric API 이름 — 같은 모양이라 AfterExtract 를 그대로 잇는다. */
    public interface AfterRender extends AfterExtract {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Event afterRender(Screen screen) { return afterExtract(screen); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Event afterRender(Screen screen, Minecraft client) { return afterExtract(screen); }
    //?}
}
