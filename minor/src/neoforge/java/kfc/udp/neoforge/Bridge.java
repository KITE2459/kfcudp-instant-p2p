// NeoForge 호환 계층 — NeoForge 이벤트를 받아 Fabric API 모양의 호출 목록(net.fabricmc.* 호환 클래스)으로 나눠 준다. 서버·클라이언트 공통 부분.
package kfc.udp.neoforge;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
//? if >=26.1.2 {
/*import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
*///?} else {
import net.neoforged.neoforge.event.level.BlockEvent;
//?}
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class Bridge {
    private Bridge() {}

    static void install(IEventBus modBus) {
        modBus.addListener(Bridge::onPayloads);
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(Bridge::onLogin);
        bus.addListener(Bridge::onLogout);
        bus.addListener(Bridge::onServerStarted);
        bus.addListener(Bridge::onServerStopping);
        bus.addListener(Bridge::onServerTick);
        bus.addListener(Bridge::onCommands);
        bus.addListener(Bridge::onBlockBreak);
        bus.addListener(Bridge::onUseBlock);
        bus.addListener(Bridge::onDeath);
    }

    private static void onPayloads(RegisterPayloadHandlersEvent e) { Net.register(e); }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        for (var l : ServerPlayConnectionEvents.JOIN.listeners) l.onPlayReady(sp.connection, null, sp.level().getServer());
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        for (var l : ServerPlayConnectionEvents.DISCONNECT.listeners) l.onPlayDisconnect(sp.connection, sp.level().getServer());
    }

    private static void onServerStarted(ServerStartedEvent e) {
        for (var l : ServerLifecycleEvents.SERVER_STARTED.listeners) l.onServerStarted(e.getServer());
    }

    private static void onServerStopping(ServerStoppingEvent e) {
        for (var l : ServerLifecycleEvents.SERVER_STOPPING.listeners) l.onServerStopping(e.getServer());
    }

    private static void onServerTick(ServerTickEvent.Post e) {
        for (var l : ServerTickEvents.END_SERVER_TICK.listeners) l.onEndTick(e.getServer());
    }

    private static void onCommands(RegisterCommandsEvent e) {
        for (var l : CommandRegistrationCallback.EVENT.listeners) l.register(e.getDispatcher(), e.getBuildContext(), e.getCommandSelection());
    }

    // 취소되지 않은 블록 부수기만(Fabric 의 AFTER 와 같게 기록용) — NeoForge 는 부수기 직전에 알린다. 이벤트 이름이 26.1.2 부터 바뀌었다(BlockEvent.BreakEvent → BreakBlockEvent).
    //? if >=26.1.2 {
    /*private static void onBlockBreak(BreakBlockEvent e) {
        if (e.isCanceled() || !(e.getLevel() instanceof Level lv)) return;
        for (var l : PlayerBlockBreakEvents.AFTER.listeners) l.afterBlockBreak(lv, e.getPlayer(), e.getPos(), e.getState(), lv.getBlockEntity(e.getPos()));
    }
    *///?} else {
    private static void onBlockBreak(BlockEvent.BreakEvent e) {
        if (e.isCanceled() || !(e.getLevel() instanceof Level lv)) return;
        for (var l : PlayerBlockBreakEvents.AFTER.listeners) l.afterBlockBreak(lv, e.getPlayer(), e.getPos(), e.getState(), lv.getBlockEntity(e.getPos()));
    }
    //?}

    private static void onUseBlock(PlayerInteractEvent.RightClickBlock e) {
        for (var l : UseBlockCallback.EVENT.listeners) {
            InteractionResult r = l.interact(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
            if (r != InteractionResult.PASS) {
                e.setCanceled(true);
                e.setCancellationResult(r);
                return;
            }
        }
    }

    private static void onDeath(LivingDeathEvent e) {
        for (var l : ServerLivingEntityEvents.AFTER_DEATH.listeners) l.afterDeath(e.getEntity(), e.getSource());
    }
}
