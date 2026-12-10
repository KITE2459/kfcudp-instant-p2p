package kfc.udp.server;

import com.mojang.brigadier.arguments.ArgumentType;

/** 명령 인자 — 26.4 는 명령 트리에 직렬화 가능한 인자 타입만 받아서(브리가디어 StringArgumentType 직접 사용 불가) 바닐라의 StringArgument 로 바꿔 준다. 값 읽기는 StringArgumentType.getString 그대로 된다. */
public final class Args {
    private Args() {}

    public static ArgumentType<String> word() {
        //? if >=26.4 {
        /*return net.minecraft.commands.arguments.StringArgument.word();
        *///?} else {
        return com.mojang.brigadier.arguments.StringArgumentType.word();
        //?}
    }

    public static ArgumentType<String> greedyString() {
        //? if >=26.4 {
        /*return net.minecraft.commands.arguments.StringArgument.greedyString();
        *///?} else {
        return com.mojang.brigadier.arguments.StringArgumentType.greedyString();
        //?}
    }

    //? if >=26.4 {
    /*// 고정된 낱말 목록으로 제안한다 — 26.4 는 제안 제공자도 직렬화 가능한 서버 전용 제안이어야 한다.
    public static com.mojang.brigadier.suggestion.SuggestionProvider<net.minecraft.commands.CommandSourceStack> suggestions(java.util.Collection<String> words) {
        return net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, ctx, b) -> {
            words.forEach(b::suggest);
            return b.buildFuture();
        });
    }
    *///?} else if >=26.1 {
    /*public static com.mojang.brigadier.suggestion.SuggestionProvider<net.minecraft.commands.CommandSourceStack> suggestions(java.util.Collection<String> words) {
        return (c, b) -> {
            words.forEach(b::suggest);
            return b.buildFuture();
        };
    }
    *///?}
}
