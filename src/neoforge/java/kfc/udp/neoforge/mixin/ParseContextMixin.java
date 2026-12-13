package kfc.udp.neoforge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
//? if >=26.4 {
/*import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

/** 26.4: 명령을 해석하는 문맥에 친 사람을 붙인다 — 없으면 우리 명령이 콘솔·방장에게도 "알 수 없는 명령"이 된다. 26.3 이하에는 대상이 없다. */
@Pseudo
@Mixin(targets = "net.minecraft.commands.ParseContext")
public interface ParseContextMixin {
    //? if >=26.4 {
    /*@Inject(method = "of(Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/commands/ParseContext;", at = @At("RETURN"), cancellable = true)
    private static void kfcudp$fromSource(CommandSourceStack sender, CallbackInfoReturnable<ParseContext> cir) {
        cir.setReturnValue(new PermissionPredicates.Sourced(cir.getReturnValue(), sender));
    }

    @Inject(method = "of(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/commands/ParseContext;", at = @At("RETURN"), cancellable = true)
    private static void kfcudp$fromPlayer(ServerPlayer sender, CallbackInfoReturnable<ParseContext> cir) {
        cir.setReturnValue(new PermissionPredicates.Sourced(cir.getReturnValue(), sender));
    }
    *///?}
}
