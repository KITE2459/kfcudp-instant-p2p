package kfc.udp.client.mixin.hostlog;

import kfc.udp.client.hostlog.HostEventLog;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.client.hostlog.SignSnapshot;
//? if >=26.1 {
/*import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
*///?} else {
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 표지판 글이 서버(방장)에서 바뀌는 순간 <b>누가</b> 바꿨는지를 남긴다(HostEventLog — 공개 방에서만, 서버로 해시 체인을 이어 보낸다). 바뀌기 전 글은 호출 시작에서, 바뀐 뒤 글은 끝에서 읽는다.
 * 클라이언트로는 알 수 없는 작성자를 채우려는 것이다. 서버 월드의 표지판만 본다(클라이언트 쪽 월드는 건너뛴다).
 */
@Mixin(SignBlockEntity.class)
public abstract class SignEditLogMixin {

    @Unique
    private String kfcudp$before;

    //? if >=26.3 {
    /*@Inject(method = "updateSignText", at = @At("HEAD"))
    private void kfcudp$pre(Player player, net.minecraft.world.level.block.entity.SignTextSlot slot, List<?> messages, CallbackInfo ci) {
        kfcudp$before = SignSnapshot.signText(this);
    }

    @Inject(method = "updateSignText", at = @At("RETURN"))
    private void kfcudp$post(Player player, net.minecraft.world.level.block.entity.SignTextSlot slot, List<?> messages, CallbackInfo ci) {
        BlockEntity be = (BlockEntity) (Object) this;
        Level level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        net.minecraft.core.BlockPos pos = be.getBlockPos();
        HostEventLog.sign(player.getUUID().toString(), P2PBanManager.profileName(player.getGameProfile()), String.valueOf(level.dimension()),
                pos.getX(), pos.getY(), pos.getZ(), kfcudp$before, SignSnapshot.signText(this));
    }
    *///?} else if >=26.1 {
    /*@Inject(method = "updateSignText", at = @At("HEAD"))
    private void kfcudp$pre(Player player, boolean front, List<?> messages, CallbackInfo ci) {
        kfcudp$before = SignSnapshot.signText(this);
    }

    @Inject(method = "updateSignText", at = @At("RETURN"))
    private void kfcudp$post(Player player, boolean front, List<?> messages, CallbackInfo ci) {
        BlockEntity be = (BlockEntity) (Object) this;
        Level level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        net.minecraft.core.BlockPos pos = be.getBlockPos();
        HostEventLog.sign(player.getUUID().toString(), P2PBanManager.profileName(player.getGameProfile()), String.valueOf(level.dimension()),
                pos.getX(), pos.getY(), pos.getZ(), kfcudp$before, SignSnapshot.signText(this));
    }
    *///?} else {
    @Inject(method = "tryChangeText", at = @At("HEAD"))
    private void kfcudp$pre(PlayerEntity player, boolean front, List<?> messages, CallbackInfo ci) {
        kfcudp$before = SignSnapshot.signText(this);
    }

    @Inject(method = "tryChangeText", at = @At("RETURN"))
    private void kfcudp$post(PlayerEntity player, boolean front, List<?> messages, CallbackInfo ci) {
        BlockEntity be = (BlockEntity) (Object) this;
        World world = be.getWorld();
        if (world == null || world.isClient()) return;
        net.minecraft.util.math.BlockPos pos = be.getPos();
        HostEventLog.sign(player.getUuid().toString(), P2PBanManager.profileName(player.getGameProfile()), String.valueOf(world.getRegistryKey().getValue()),
                pos.getX(), pos.getY(), pos.getZ(), kfcudp$before, SignSnapshot.signText(this));
    }
    //?}
}
