package kfc.udp.client.mixin.hostlog;

import kfc.udp.client.hostlog.HostEventLog;
import kfc.udp.client.hostlog.HostEvents;
import kfc.udp.client.moderation.P2PBanManager;
//? if >=26.1 {
/*import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
*///?} else {
import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.world.World;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 블록을 놓는 순간 누가 어디에 무엇을 놓았는지를 방장 기록(HostEventLog)에 센다 — 블록 놓기는 Fabric 이벤트가 없어 여기서 본다. 놓은 자리의 블록이 이 아이템의 블록일 때만 센다(놓기에 실패하면 건너뛴다).
 * 기록은 청크별로 모아 1분마다 요약으로 나간다(공개 방에서만).
 */
//? if >=26.1 {
/*@Mixin(BlockItem.class)
public abstract class BlockPlaceLogMixin {
    @Inject(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;", at = @At("RETURN"))
    private void kfcudp$placed(BlockPlaceContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        Level level = ctx.getLevel();
        if (level.isClientSide() || !(ctx.getPlayer() instanceof ServerPlayer sp)) return;
        net.minecraft.core.BlockPos pos = ctx.getClickedPos();
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() != ((BlockItem) (Object) this).getBlock()) return;
        HostEventLog.block(sp.getUUID().toString(), P2PBanManager.profileName(sp.getGameProfile()), String.valueOf(level.dimension()),
                pos.getX(), pos.getY(), pos.getZ(), true, HostEvents.blockIdOf(st));
    }
}
*///?} else {
@Mixin(BlockItem.class)
public abstract class BlockPlaceLogMixin {
    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;", at = @At("RETURN"))
    private void kfcudp$placed(ItemPlacementContext ctx, CallbackInfoReturnable<ActionResult> cir) {
        World world = ctx.getWorld();
        if (world.isClient() || !(ctx.getPlayer() instanceof ServerPlayerEntity sp)) return;
        net.minecraft.util.math.BlockPos pos = ctx.getBlockPos();
        BlockState st = world.getBlockState(pos);
        if (st.getBlock() != ((BlockItem) (Object) this).getBlock()) return;
        HostEventLog.block(sp.getUuid().toString(), P2PBanManager.profileName(sp.getGameProfile()), String.valueOf(world.getRegistryKey().getValue()),
                pos.getX(), pos.getY(), pos.getZ(), true, HostEvents.blockIdOf(st));
    }
}
//?}
