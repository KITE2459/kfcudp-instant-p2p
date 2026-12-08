package kfc.udp.client.mixin.ui;

import kfc.udp.client.DevBadge;
import kfc.udp.client.moderation.P2PBanManager;
//? if >=26.1 {
/*import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 탭 목록의 개발자·서포터·방장 표시 — 서버가 보낸 이름에 넣지 않고 그릴 때마다 바닐라가 만든 이름(팀 접두·접미어, 게임 모드 서식 포함)
 * 뒤에 붙인다. 서버 쪽에서 표시 이름을 정해 보내면 접속할 때 한 번 굳어, 바닐라가 팀 접두·접미어를 입히지 못하고 방을 닫아도
 * 옛 표시가 남았다. 배지 문자열은 이름 맨 끝에 붙으므로 팀 접미어가 있으면 그 뒤에 온다(DevNameMixin 의 이름표·채팅과 같다).
 */
//? if >=26.1 {
/*@Mixin(PlayerTabOverlay.class)
*///?} else {
@Mixin(PlayerListHud.class)
//?}
public abstract class TabNameMixin {

    //? if >=26.1 {
    /*@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void kfcudp$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        var id = P2PBanManager.profileId(info.getProfile());
        if (DevBadge.shouldDecorate(id)) cir.setReturnValue(DevBadge.decorate(id, cir.getReturnValue()));
    }
    *///?} else {
    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
    private void kfcudp$badge(PlayerListEntry entry, CallbackInfoReturnable<Text> cir) {
        var id = P2PBanManager.profileId(entry.getProfile());
        if (DevBadge.shouldDecorate(id)) cir.setReturnValue(DevBadge.decorate(id, cir.getReturnValue()));
    }
    //?}
}
