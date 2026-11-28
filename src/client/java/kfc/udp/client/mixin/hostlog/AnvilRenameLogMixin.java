package kfc.udp.client.mixin.hostlog;

import kfc.udp.client.hostlog.HostEventLog;
import kfc.udp.client.moderation.P2PBanManager;
//? if >=26.1 {
/*import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
*///?} else {
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 모루로 아이템 이름을 바꾸면 방장 사건 기록(HostEventLog)에 남긴다 — 표지판·책처럼 사람이 적은 글이 게임 안에 남는 길이라서다.
 * 결과 칸을 만들 때(updateResult / 26.x createResult) 결과물 이름을 적어 두고, 꺼낼 때(onTakeOutput / 26.x onTake) 첫 입력 칸의 이름과
 * 비교해 같으면(수리·마법 부여만) 남기지 않는다. 꺼낼 때 넘어오는 결과물은 쓰지 않는다 — Shift 클릭이면 이미 인벤토리로 옮겨진 빈 칸이라
 * 아이템이 공기(minecraft:air), 이름이 "공기"로 왔다. 첫 입력 칸은 꺼내는 순간까지 그대로라 원래 아이템·이름을 거기서 읽는다.
 * 방장(내장 서버) 쪽 호출만 센다 — 클라이언트가 미리 그려 보는 호출은 ServerPlayer 가 아니라 건너뛴다.
 */
//? if >=26.1 {
/*@Mixin(AnvilMenu.class)
public abstract class AnvilRenameLogMixin {
    @Unique
    private String kfcudp$resultName; // 마지막으로 만든 결과물 이름(결과가 없으면 null)

    @Inject(method = "createResult", at = @At("RETURN"))
    private void kfcudp$noteResult(CallbackInfo ci) {
        ItemStack out = ((AbstractContainerMenu) (Object) this).getSlot(2).getItem(); // 0·1 은 입력, 2 는 결과 칸
        kfcudp$resultName = out.isEmpty() ? null : out.getHoverName().getString();
    }

    @Inject(method = "onTake", at = @At("HEAD"))
    private void kfcudp$onTake(Player player, ItemStack taken, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer sp) || kfcudp$resultName == null) return;
        ItemStack input = ((AbstractContainerMenu) (Object) this).getSlot(0).getItem();
        HostEventLog.anvil(sp.getUUID().toString(), P2PBanManager.profileName(sp.getGameProfile()),
                BuiltInRegistries.ITEM.getKey(input.getItem()).toString(), input.getHoverName().getString(), kfcudp$resultName);
    }
}
*///?} else {
@Mixin(AnvilScreenHandler.class)
public abstract class AnvilRenameLogMixin {
    @Unique
    private String kfcudp$resultName; // 마지막으로 만든 결과물 이름(결과가 없으면 null)

    @Inject(method = "updateResult", at = @At("RETURN"))
    private void kfcudp$noteResult(CallbackInfo ci) {
        ItemStack out = ((ScreenHandler) (Object) this).getSlot(2).getStack(); // 0·1 은 입력, 2 는 결과 칸
        kfcudp$resultName = out.isEmpty() ? null : out.getName().getString();
    }

    @Inject(method = "onTakeOutput", at = @At("HEAD"))
    private void kfcudp$onTake(PlayerEntity player, ItemStack taken, CallbackInfo ci) {
        if (!(player instanceof ServerPlayerEntity sp) || kfcudp$resultName == null) return;
        ItemStack input = ((ScreenHandler) (Object) this).getSlot(0).getStack();
        HostEventLog.anvil(sp.getUuid().toString(), P2PBanManager.profileName(sp.getGameProfile()),
                Registries.ITEM.getId(input.getItem()).toString(), input.getName().getString(), kfcudp$resultName);
    }
}
//?}
