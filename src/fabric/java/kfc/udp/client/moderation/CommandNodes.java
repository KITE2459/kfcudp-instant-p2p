package kfc.udp.client.moderation;

import com.mojang.brigadier.tree.CommandNode;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.function.Predicate;
import org.slf4j.LoggerFactory;

/**
 * 이미 등록된 바닐라 명령 노드를 손보는 곳. Brigadier 는 같은 이름을 다시 등록하면 자식만 합치고 {@code requirement} 는 기존 것을 남기며, 노드를 지우는 API 도 없다.
 * Mixin 이 아니라 리플렉션인 이유: NeoForge 는 라이브러리(brigadier)에 Mixin 을 적용하지 않는다.
 */
final class CommandNodes {

    private CommandNodes() {}

    static void remove(CommandNode<?> root, String name) {
        for (String field : new String[] {"children", "literals"}) {
            try {
                ((Map<?, ?>) field(field).get(root)).remove(name);
            } catch (ReflectiveOperationException | RuntimeException e) {
                warn(name, e);
            }
        }
    }

    static void setRequirement(CommandNode<?> node, Predicate<?> requirement) {
        if (node == null) return;
        try {
            field("requirement").set(node, requirement);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warn(node.getName(), e);
        }
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = CommandNode.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void warn(String command, Exception e) {
        LoggerFactory.getLogger("instant-p2p").warn("[instant-p2p] 명령 /{} 을 고치지 못했다: {}", command, e.toString());
    }
}
