package kfc.udp.server;

import kfc.udp.core.hostlog.HostEventLog;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

/**
 * 방장(서버) 쪽 게임 사건을 {@link HostEventLog} 로 이어 주는 곳 — 블록 부수기, 상자 같은 보관함 열기, 플레이어 사망. 서버 월드의 일만 본다(클라이언트 쪽 호출은 건너뛴다).
 * 블록 설치는 이벤트가 없어 믹스인(BlockPlaceLogMixin)이, 접속·퇴장은 KfcudpClient 의 기존 핸들러가, 명령어는 ChatGuardCommandMixin 이 부른다.
 * 공개 방이 아니면 HostEventLog 가 바로 버린다. 이 클래스만 게임 타입을 쓴다.
 */
public final class HostEvents {

    private HostEvents() {}

    /** {@code GameProfile#getId()} → {@code id()} (1.21.9+, record 화) */
    public static java.util.UUID profileId(com.mojang.authlib.GameProfile profile) {
        //? if >=1.21.9 {
        /*return profile.id();
        *///?} else {
        return profile.getId();
        //?}
    }

    /** {@code GameProfile#getName()} → {@code name()} (1.21.9+, record 화) — 클라이언트 모드와 서버 어댑터가 같이 쓴다. */
    public static String profileName(com.mojang.authlib.GameProfile profile) {
        //? if >=1.21.9 {
        /*return profile.name();
        *///?} else {
        return profile.getName();
        //?}
    }

    // 플레이어가 있는 차원 — 1.21.9 부터 Yarn 에서 getWorld 가 getEntityWorld 로 바뀌었다.
    //? if >=26.1 {
    /*private static String dimOf(net.minecraft.server.level.ServerPlayer sp) {
        return String.valueOf(sp.level().dimension());
    }
    *///?}
    //? if >=1.21.9 <26.1 {
    /*private static String dimOf(net.minecraft.server.network.ServerPlayerEntity sp) {
        return String.valueOf(sp.getEntityWorld().getRegistryKey().getValue());
    }
    *///?}
    //? if <1.21.9 {
    private static String dimOf(net.minecraft.server.network.ServerPlayerEntity sp) {
        return String.valueOf(sp.getWorld().getRegistryKey().getValue());
    }
    //?}

    //? if >=26.1 {
    /*private static String blockId(net.minecraft.world.level.block.state.BlockState st) {
        return String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()));
    }

    public static String blockIdOf(net.minecraft.world.level.block.state.BlockState st) {
        return blockId(st);
    }

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (world.isClientSide() || !(player instanceof net.minecraft.server.level.ServerPlayer sp)) return;
            HostEventLog.block(sp.getUUID().toString(), profileName(sp.getGameProfile()), String.valueOf(world.dimension()),
                    pos.getX(), pos.getY(), pos.getZ(), false, blockId(state));
            if (blockId(state).contains("sign") || blockId(state).endsWith(":lectern")) {
                HostEventLog.signBroken(sp.getUUID().toString(), profileName(sp.getGameProfile()), String.valueOf(world.dimension()), pos.getX(), pos.getY(), pos.getZ());
            }
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                net.minecraft.core.BlockPos pos = hit.getBlockPos();
                if (world.getBlockEntity(pos) instanceof net.minecraft.world.Container) {
                    HostEventLog.open(sp.getUUID().toString(), profileName(sp.getGameProfile()), String.valueOf(world.dimension()),
                            pos.getX(), pos.getY(), pos.getZ(), blockId(world.getBlockState(pos)));
                }
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof net.minecraft.server.level.ServerPlayer sp)) return;
            net.minecraft.world.entity.Entity att = source.getEntity();
            String killer = null, kname = "";
            if (att instanceof net.minecraft.server.level.ServerPlayer ap) {
                killer = ap.getUUID().toString();
                kname = "player";
            } else if (att != null) {
                kname = String.valueOf(net.minecraft.world.entity.EntityType.getKey(att.getType()));
            }
            HostEventLog.death(sp.getUUID().toString(), profileName(sp.getGameProfile()), dimOf(sp),
                    (int) sp.getX(), (int) sp.getY(), (int) sp.getZ(), killer, kname);
        });
    }
    *///?} else {
    private static String blockId(net.minecraft.block.BlockState st) {
        return String.valueOf(net.minecraft.registry.Registries.BLOCK.getId(st.getBlock()));
    }

    public static String blockIdOf(net.minecraft.block.BlockState st) {
        return blockId(st);
    }

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (world.isClient() || !(player instanceof net.minecraft.server.network.ServerPlayerEntity sp)) return;
            HostEventLog.block(sp.getUuid().toString(), profileName(sp.getGameProfile()), String.valueOf(world.getRegistryKey().getValue()),
                    pos.getX(), pos.getY(), pos.getZ(), false, blockId(state));
            if (blockId(state).contains("sign") || blockId(state).endsWith(":lectern")) {
                HostEventLog.signBroken(sp.getUuid().toString(), profileName(sp.getGameProfile()), String.valueOf(world.getRegistryKey().getValue()), pos.getX(), pos.getY(), pos.getZ());
            }
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClient() && player instanceof net.minecraft.server.network.ServerPlayerEntity sp) {
                net.minecraft.util.math.BlockPos pos = hit.getBlockPos();
                if (world.getBlockEntity(pos) instanceof net.minecraft.inventory.Inventory) {
                    HostEventLog.open(sp.getUuid().toString(), profileName(sp.getGameProfile()), String.valueOf(world.getRegistryKey().getValue()),
                            pos.getX(), pos.getY(), pos.getZ(), blockId(world.getBlockState(pos)));
                }
            }
            return net.minecraft.util.ActionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof net.minecraft.server.network.ServerPlayerEntity sp)) return;
            net.minecraft.entity.Entity att = source.getAttacker();
            String killer = null, kname = "";
            if (att instanceof net.minecraft.server.network.ServerPlayerEntity ap) {
                killer = ap.getUuid().toString();
                kname = "player";
            } else if (att != null) {
                kname = String.valueOf(net.minecraft.entity.EntityType.getId(att.getType()));
            }
            HostEventLog.death(sp.getUuid().toString(), profileName(sp.getGameProfile()), dimOf(sp),
                    (int) sp.getX(), (int) sp.getY(), (int) sp.getZ(), killer, kname);
        });
    }
    //?}
}
