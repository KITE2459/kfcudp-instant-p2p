package kfc.udp.client.mixin.common;

import kfc.udp.server.LogTexts;
import kfc.udp.core.hostlog.HostEventLog;
import kfc.udp.server.HostEvents;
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
        // 책 내용은 글 거르기를 거쳐 서버 스레드에서 나중에 적용된다 — 이 메서드가 끝난 시점엔 아직 안 바뀌어 있다. 그 작업 뒤에 비교하도록 서버 큐 맨 뒤로 미룬다.
        String before = kfcudp$before;
        int slot = packet.slot();
        String id = player.getUUID().toString(), name = HostEvents.profileName(player.getGameProfile());
        var srv = player.level().getServer();
        Runnable log = () -> HostEventLog.book(id, name, slot, before, kfcudp$describe(slot));
        if (srv == null) log.run(); else srv.execute(() -> srv.execute(log));
    }

    @Unique
    private String kfcudp$describe(int slot) {
        try {
            if (slot < 0 || slot >= player.getInventory().getContainerSize()) return "";
            return LogTexts.bookJson(player.getInventory().getItem(slot));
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
        // 책 내용은 글 거르기(filterTexts)를 거쳐 서버 스레드에서 나중에 적용된다 — 이 메서드가 끝난 시점엔 아직 안 바뀌어 있다. 그 작업 뒤에 비교하도록 서버 큐 맨 뒤로 미룬다.
        String before = kfcudp$before;
        int slot = packet.slot();
        String id = player.getUuid().toString(), name = HostEvents.profileName(player.getGameProfile());
        var srv = kfcudp$server();
        Runnable log = () -> HostEventLog.book(id, name, slot, before, kfcudp$describe(slot));
        if (srv == null) log.run(); else srv.execute(() -> srv.execute(log));
    }

    // 1.21.9 부터 플레이어의 월드 접근자 이름이 바뀌었다 — 서버를 얻는 길만 갈라 둔다
    //? if >=1.21.9 {
    /*@Unique
    private net.minecraft.server.MinecraftServer kfcudp$server() {
        return player.getEntityWorld().getServer();
    }
    *///?} else {
    @Unique
    private net.minecraft.server.MinecraftServer kfcudp$server() {
        return player.getServer();
    }
    //?}

    @Unique
    private String kfcudp$describe(int slot) {
        try {
            if (slot < 0 || slot >= player.getInventory().size()) return "";
            return LogTexts.bookJson(player.getInventory().getStack(slot));
        } catch (RuntimeException e) {
            return "";
        }
    }
}
//?}
