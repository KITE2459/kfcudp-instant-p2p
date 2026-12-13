// NeoForge 호환 계층 — 같은 이름의 Fabric API 클래스. 26.4 명령 조건(kfc.udp.server.Perm)이 쓴다. 이어 주는 쪽은 kfc.udp.neoforge.mixin.CommandPermissionMixin.
package net.fabricmc.fabric.api.permission.v1;

//? if >=26.4 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.storage.loot.Validatable;
import net.minecraft.commands.arguments.ValidationWrapper;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.function.Predicate;

public final class PermissionPredicates {
    private PermissionPredicates() {}

    // 26.4 는 명령을 해석할 때 권한 목록만 든 ParseContext 로 조건을 검사한다 — 누가 쳤는지 같이 들고 다니게 감싼다(ParseContextMixin).
    public record Sourced(ParseContext base, Object source) implements ParseContext {
        @Override public PermissionSet permissions() { return base.permissions(); }
        @Override public boolean allowsSelectors() { return base.allowsSelectors(); }
        @Override public HolderGetter.Provider holderGetters() { return base.holderGetters(); }
        @Override public FeatureFlagSet enabledFeatures() { return base.enabledFeatures(); }
        @Override
        public <T extends Validatable> ValidationWrapper<T> getOrCreateValidationWrapper(Holder<T> element, ContextKeySet keys) throws CommandSyntaxException {
            return base.getOrCreateValidationWrapper(element, keys);
        }
    }

    // 조건이 불리는 자리: 해석(Sourced = 콘솔·접속자), 명령 트리 전송(ServerPlayerSuggestionContext), 그 밖의 CommandSourceStack. 누구인지 모르면 값이 없다.
    public static final class Custom<T> implements Predicate<T> {
        private final Predicate<PermissionContext> test;

        private Custom(Predicate<PermissionContext> test) { this.test = test; }

        @Override
        public boolean test(T source) {
            return check(source);
        }

        @SuppressWarnings("unchecked")
        public boolean check(Object context) {
            Object source = context instanceof Sourced s ? s.source() : context;
            return this.test.test(new PermissionContext() {
                @Override
                public <V> V orElse(Key<V> key, V fallback) {
                    if (key == COMMAND_SOURCE_STACK && source instanceof CommandSourceStack s) return (V) s;
                    if (key == ENTITY && source instanceof ServerPlayerSuggestionContext s) return (V) s.entity();
                    if (key == ENTITY && source instanceof ServerPlayer p) return (V) p;
                    return fallback;
                }
            });
        }
    }

    public static <T> Predicate<T> custom(Predicate<PermissionContext> test, boolean ignored) {
        return new Custom<>(test);
    }
}
*///?}
