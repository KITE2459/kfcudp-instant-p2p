package kfc.udp.merged;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * 통합 jar 의 <b>공통</b> 믹스인 설정용 선택기 — {@link MixinSelect}(클라이언트 설정)와 같은 일을 하되 환경까지 본다: 지금 마크 버전의 묶음일 때만, 그리고 양쪽에서
 * 로드할 것은 항상, 전용 서버 전용 것은 전용 서버에서만 내놓는다. 클라이언트 소스에 두지 않는 이유는 전용 서버가 클라이언트 소스의 클래스를 못 읽기 때문이다.
 */
public final class MixinSelectCommon implements IMixinConfigPlugin {
    private List<String> mine = List.of();

    @Override public void onLoad(String mixinPackage) {
        // 패키지는 kfc.udp.mixins.gN.common — 묶음 이름은 끝에서 두 번째
        String[] seg = mixinPackage.split("\\.");
        String g = seg[seg.length - 2];
        if (g.equals(Variants.group())) mine = Variants.commonMixins(g, FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER);
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return mine; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
