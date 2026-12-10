// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.client.screen.v1;

import kfc.udp.neoforge.mixin.ScreenInvoker;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;

public final class Screens {
    private Screens() {}

    /** 1.21.x 의 이름 — getWidgets 와 같은 목록. */
    public static List<AbstractWidget> getButtons(Screen screen) { return getWidgets(screen); }

    /** 화면의 위젯 목록 — 읽기와 함께 추가·삭제가 바로 화면에 반영된다(Fabric 의 목록과 같은 쓰임). */
    public static List<AbstractWidget> getWidgets(Screen screen) {
        return new AbstractList<>() {
            private List<AbstractWidget> now() {
                List<AbstractWidget> l = new ArrayList<>();
                for (GuiEventListener c : screen.children()) if (c instanceof AbstractWidget w) l.add(w);
                return l;
            }

            @Override public AbstractWidget get(int i) { return now().get(i); }

            @Override public int size() { return now().size(); }

            @Override public boolean add(AbstractWidget w) {
                ((ScreenInvoker) screen).kfcudp$addRenderableWidget(w);
                return true;
            }

            @Override public AbstractWidget remove(int i) {
                AbstractWidget w = get(i);
                ((ScreenInvoker) screen).kfcudp$removeWidget(w);
                return w;
            }

            @Override public boolean remove(Object o) {
                if (!(o instanceof AbstractWidget w) || !now().contains(w)) return false;
                ((ScreenInvoker) screen).kfcudp$removeWidget(w);
                return true;
            }
        };
    }
}
