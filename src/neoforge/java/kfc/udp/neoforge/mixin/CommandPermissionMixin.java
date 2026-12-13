package kfc.udp.neoforge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
//? if >=26.4 {
/*import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;
*///?}

/**
 * 26.4 는 명령의 {@code requires} 를 바닐라 PermissionProviderCheck 로만 받고 나머지는 예외를 던진다. 우리 조건(방장·OP·콘솔)은 게임 상태를 봐야 해서
 * 그 모양이 될 수 없으므로, 호환 계층의 {@code PermissionPredicates.Custom} 만 그대로 통과시킨다(Fabric 은 Fabric API 가 같은 일을 한다). 26.3 이하에는 대상이 없다.
 */
@Pseudo
@Mixin(targets = "net.minecraft.commands.CommandBox")
public abstract class CommandPermissionMixin {
    //? if >=26.4 {
    /*@Inject(method = "convertNodePermissionCheck", at = @At("HEAD"), cancellable = true)
    private static void kfcudp$keepCustom(Predicate<?> original, CallbackInfoReturnable<Predicate<?>> cir) {
        if (original instanceof PermissionPredicates.Custom<?>) cir.setReturnValue(original);
    }

    @Inject(method = "canNodeRun", at = @At("HEAD"), cancellable = true)
    private static void kfcudp$customCanRun(CommandNode<?> node, @Coerce Object context, CallbackInfoReturnable<Boolean> cir) {
        Object requirement = node.getRequirement();
        if (requirement instanceof PermissionPredicates.Custom<?> custom) cir.setReturnValue(custom.check(context));
    }
    *///?}
}
