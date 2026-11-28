package kfc.udp.client.mixin.hostlog;

import kfc.udp.client.hostlog.BookSnapshot;
import kfc.udp.client.hostlog.HostEventLog;
import kfc.udp.client.moderation.P2PBanManager;
//? if >=26.1 {
/*import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
*///?} else {
import net.minecraft.network.packet.c2s.play.BookUpdateC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 책과 깃펜을 쓰거나 서명하는 순간 <b>누가</b> 어떤 내용으로 바꿨는지를 남긴다(HostEventLog — 공개 방에서만). 서버가 책 갱신 패킷을 처리하기 전과 후에 같은 칸의 책을 요약해서 보낸다.
 * 클라이언트로는 알 수 없는 작성자를 채우려는 것이다.
 */
//? if >=26.1 {
/*@Mixin(ServerGamePacketListenerImpl.class)
public abstract class BookEditLogMixin {
    @Shadow public ServerPlayer player;

    @Unique
    private String kfcudp$before = "";

    @Inject(method = "handleEditBook", at = @At("HEAD"))
    private void kfcudp$pre(ServerboundEditBookPacket packet, CallbackInfo ci) {
        kfcudp$before = kfcudp$describe(packet.slot());
    }

    @Inject(method = "handleEditBook", at = @At("RETURN"))
    private void kfcudp$post(ServerboundEditBookPacket packet, CallbackInfo ci) {
        HostEventLog.book(player.getUUID().toString(), P2PBanManager.profileName(player.getGameProfile()), packet.slot(), kfcudp$before, kfcudp$describe(packet.slot()));
    }

    @Unique
    private String kfcudp$describe(int slot) {
        try {
            if (slot < 0 || slot >= player.getInventory().getContainerSize()) return "";
            return BookSnapshot.describeStack(player.getInventory().getItem(slot));
        } catch (RuntimeException e) {
            return "";
        }
    }
}
*///?} else {
@Mixin(ServerPlayNetworkHandler.class)
public abstract class BookEditLogMixin {
    @Shadow public ServerPlayerEntity player;

    @Unique
    private String kfcudp$before = "";

    @Inject(method = "onBookUpdate", at = @At("HEAD"))
    private void kfcudp$pre(BookUpdateC2SPacket packet, CallbackInfo ci) {
        kfcudp$before = kfcudp$describe(packet.slot());
    }

    @Inject(method = "onBookUpdate", at = @At("RETURN"))
    private void kfcudp$post(BookUpdateC2SPacket packet, CallbackInfo ci) {
        HostEventLog.book(player.getUuid().toString(), P2PBanManager.profileName(player.getGameProfile()), packet.slot(), kfcudp$before, kfcudp$describe(packet.slot()));
    }

    @Unique
    private String kfcudp$describe(int slot) {
        try {
            if (slot < 0 || slot >= player.getInventory().size()) return "";
            return BookSnapshot.describeStack(player.getInventory().getStack(slot));
        } catch (RuntimeException e) {
            return "";
        }
    }
}
//?}
