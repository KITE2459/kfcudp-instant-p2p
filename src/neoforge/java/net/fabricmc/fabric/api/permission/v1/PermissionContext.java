// NeoForge 호환 계층 — 같은 이름의 Fabric API 클래스. 26.4 명령 조건(kfc.udp.server.Perm)이 쓴다. 이어 주는 쪽은 kfc.udp.neoforge.mixin.CommandPermissionMixin.
package net.fabricmc.fabric.api.permission.v1;

//? if >=26.4 {
/*import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.entity.Entity;

public interface PermissionContext {
    interface Key<T> {}

    Key<CommandSourceStack> COMMAND_SOURCE_STACK = new Key<>() {};
    Key<Entity> ENTITY = new Key<>() {};

    <T> T orElse(Key<T> key, T fallback);
}
*///?}
