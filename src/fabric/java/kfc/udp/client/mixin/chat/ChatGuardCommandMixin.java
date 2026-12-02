package kfc.udp.client.mixin.chat;

import com.mojang.brigadier.ParseResults;
import kfc.udp.client.chatguard.ChatGuard;
import kfc.udp.client.chatguard.CommandForge;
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
 * 채팅성 명령(/me, /msg, /tell, /teammsg 등)에도 채팅과 같은 규칙을 건다(ChatGuard) — 도배 킥·공개 방 쿨타임·관전 대기 중 금지. 안 그러면 /me 로 우회한다.
 * 명령은 서버 어디서 오든 이 한 곳을 지나므로 여기서 본다. 서버 콘솔이 실행한 명령(플레이어 없음)은 대상이 아니다.
 */
//? if >=26.1 {
/*@Mixin(Commands.class)
public abstract class ChatGuardCommandMixin {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void kfcudp$chatCommand(ParseResults<CommandSourceStack> parseResults, String command, CallbackInfo ci) {
        CommandSourceStack root = parseResults.getContext().getSource();
        ServerPlayer p = root.getPlayer();
        // /execute as <방장> run op … 로 방장 행세를 하는 우회 — 처음 명령을 낸 개체와 실제로 실행될 개체가 다르면 방장 전용 명령은 막는다.
        // 명령 블록처럼 플레이어가 아닌 소스(개체 없음)가 /execute as <방장> 으로 감싸는 것도 같다. 서버 콘솔의 평범한 명령(개체 없음 → 개체 없음)은 영향이 없다.
        String eff = CommandForge.effective(parseResults, command);
        net.minecraft.world.entity.Entity lastEntity = ((CommandSourceStack) CommandForge.lastSource(parseResults)).getEntity();
        if (kfc.udp.core.chatguard.CommandNames.isPrivileged(eff) && lastEntity != null && lastEntity != root.getEntity()) {
            ci.cancel();
            return;
        }
        if (p == null) return;
        kfc.udp.core.hostlog.HostEventLog.command(kfc.udp.client.moderation.P2PBanManager.profileId(p.getGameProfile()).toString(), kfc.udp.client.moderation.P2PBanManager.profileName(p.getGameProfile()), command);
        if (!ChatGuard.allowCommand(p, command)) { ci.cancel(); return; }
        if (!eff.equals(command) && !ChatGuard.allowCommand(p, eff)) ci.cancel(); // /execute … run say 도 채팅과 같은 규칙
    }
}
*///?} else {
@Mixin(CommandManager.class)
public abstract class ChatGuardCommandMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private void kfcudp$chatCommand(ParseResults<ServerCommandSource> parseResults, String command, CallbackInfo ci) {
        ServerCommandSource root = parseResults.getContext().getSource();
        ServerPlayerEntity p = root.getPlayer();
        // /execute as <방장> run op … 로 방장 행세를 하는 우회 — 처음 명령을 낸 개체와 실제로 실행될 개체가 다르면 방장 전용 명령은 막는다.
        // 명령 블록처럼 플레이어가 아닌 소스(개체 없음)가 /execute as <방장> 으로 감싸는 것도 같다. 서버 콘솔의 평범한 명령(개체 없음 → 개체 없음)은 영향이 없다.
        String eff = CommandForge.effective(parseResults, command);
        net.minecraft.entity.Entity lastEntity = ((ServerCommandSource) CommandForge.lastSource(parseResults)).getEntity();
        if (kfc.udp.core.chatguard.CommandNames.isPrivileged(eff) && lastEntity != null && lastEntity != root.getEntity()) {
            ci.cancel();
            return;
        }
        if (p == null) return;
        kfc.udp.core.hostlog.HostEventLog.command(kfc.udp.client.moderation.P2PBanManager.profileId(p.getGameProfile()).toString(), kfc.udp.client.moderation.P2PBanManager.profileName(p.getGameProfile()), command);
        if (!ChatGuard.allowCommand(p, command)) { ci.cancel(); return; }
        if (!eff.equals(command) && !ChatGuard.allowCommand(p, eff)) ci.cancel(); // /execute … run say 도 채팅과 같은 규칙
    }
}
//?}
