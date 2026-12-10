// NeoForge 진입점(@Mod 는 이 클래스 하나) — 통합 jar 에서는 이 마크 버전의 묶음에 든 KfcudpNeoForge 로 넘긴다. 버전별 개발 빌드는 옮기지 않은 이름을 쓴다.
package kfc.udp.nfmerged;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod("instant_p2p")
public final class NeoEntry {
    public NeoEntry(IEventBus modBus) {
        String g = NeoVariants.group();
        String pkg = g == null ? "kfc.udp." : "kfc.udp." + g + ".";
        try {
            Class.forName(pkg + "neoforge.KfcudpNeoForge").getDeclaredConstructor(IEventBus.class, String.class).newInstance(modBus, pkg);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("instant-p2p 시작 실패", e);
        }
    }
}
