// 통합 jar 의 NeoForge 믹스인 설정용 선택기 — 묶음마다 설정이 있고 목록은 비어 있다. 지금 마크 버전의 묶음일 때만 믹스인을 내놓고, 클라이언트·서버 전용 목록은 환경에 맞게 고른다.
package kfc.udp.nfmerged;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class NeoMixinSelect implements IMixinConfigPlugin {
    private List<String> mine = List.of();

    @Override public void onLoad(String mixinPackage) {
        // 패키지는 kfc.udp.nN.… — 묶음 이름은 세 번째 마디
        String g = mixinPackage.split("[.]")[2];
        if (g.equals(NeoVariants.group())) mine = NeoVariants.mixins(mixinPackage);
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return mine; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
