package kfc.udp.server;

import java.util.function.Predicate;

/**
 * 명령의 {@code requires} 조건을 26.4 가 받아 주는 모양으로 감싼다. 26.4 는 명령 트리에 권한 조건을 직렬화 가능한 형태(바닐라 PermissionProviderCheck 나
 * Fabric 의 PermissionPredicates)로만 받는다 — 우리 조건(방장인가·방장이 OP 를 줬는가·서버 콘솔인가)은 게임 상태를 보는 코드라 {@code PermissionPredicates.custom}
 * 으로 감싼다. 명령 소스를 못 얻는 자리(클라이언트의 제안 목록 등)는 {@code false}(보이지 않음)이고, 실제 실행은 진짜 소스로 다시 확인한다. 26.3 이하에서는 그대로 돌려준다.
 */
public final class Perm {
    private Perm() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <S> Predicate<S> of(Predicate<S> p) {
        //? if >=26.4 {
        /*return (Predicate<S>) (Predicate) net.fabricmc.fabric.api.permission.v1.PermissionPredicates.<net.minecraft.commands.CommandSourceStack>custom(ctx -> {
            // 명령을 실행할 때는 소스가 오고, 접속자에게 명령 트리를 보낼 때는 그 접속자(개체)만 온다 — 둘 다 같은 판단을 하도록 소스로 맞춘다.
            net.minecraft.commands.CommandSourceStack s = null;
            Object o = ctx.orElse((net.fabricmc.fabric.api.permission.v1.PermissionContext.Key<Object>) (Object) net.fabricmc.fabric.api.permission.v1.PermissionContext.COMMAND_SOURCE_STACK, null);
            if (o instanceof net.minecraft.commands.CommandSourceStack c) s = c;
            else {
                Object e = ctx.orElse((net.fabricmc.fabric.api.permission.v1.PermissionContext.Key<Object>) (Object) net.fabricmc.fabric.api.permission.v1.PermissionContext.ENTITY, null);
                if (e instanceof net.minecraft.server.level.ServerPlayer sp) s = sp.createCommandSourceStack();
            }
            return s != null && ((Predicate) p).test(s);
        }, false);
        *///?} else {
        return p;
        //?}
    }
}
