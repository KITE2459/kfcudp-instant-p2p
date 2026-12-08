package kfc.udp.client.mixin.common;

import com.mojang.brigadier.ParseResults;
import kfc.udp.core.hostlog.HostEventLog;
import kfc.udp.server.HostEvents;
//? if >=26.1 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * <b>전용 서버에서만</b> 로드된다(설정의 server 목록) — 플레이어가 낸 모든 명령어를 방장 기록에 남긴다(귓속말 같은 채팅성 명령은 본문까지). 클라이언트 내장 서버에서는
 * 같은 일을 ChatGuardCommandMixin 이 하므로 거기서는 로드하지 않는다(두 번 기록되지 않게). 서버 콘솔이 실행한 명령(플레이어 없음)은 대상이 아니다.
 */
//? if >=26.1 {
/*
//? if >=26.4 {
/^@Mixin(Commands.class)
public abstract class ServerCommandLogMixin {
    @Inject(method = "performCommand", at = @At("HEAD"))
    private static void kfcudp$logCommand(CommandSourceStack source, net.minecraft.commands.ParseBox.Result result, String command, CallbackInfo ci) {
        ServerPlayer p = source.getPlayer();
        if (p == null) return;
        HostEventLog.command(HostEvents.profileId(p.getGameProfile()).toString(), HostEvents.profileName(p.getGameProfile()), command);
    }
}
^///?} else {
@Mixin(Commands.class)
public abstract class ServerCommandLogMixin {
    @Inject(method = "performCommand", at = @At("HEAD"))
    private void kfcudp$logCommand(ParseResults<CommandSourceStack> parseResults, String command, CallbackInfo ci) {
        ServerPlayer p = parseResults.getContext().getSource().getPlayer();
        if (p == null) return;
        HostEventLog.command(HostEvents.profileId(p.getGameProfile()).toString(), HostEvents.profileName(p.getGameProfile()), command);
    }
}
//?}
*///?} else {
@Mixin(CommandManager.class)
public abstract class ServerCommandLogMixin {
    @Inject(method = "execute", at = @At("HEAD"))
    private void kfcudp$logCommand(ParseResults<ServerCommandSource> parseResults, String command, CallbackInfo ci) {
        ServerPlayerEntity p = parseResults.getContext().getSource().getPlayer();
        if (p == null) return;
        HostEventLog.command(HostEvents.profileId(p.getGameProfile()).toString(), HostEvents.profileName(p.getGameProfile()), command);
    }
}
//?}
