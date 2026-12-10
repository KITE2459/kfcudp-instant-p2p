package kfc.udp.client.moderation;

/** 명령 자동완성 — 문자열 목록으로 제안을 만드는 바닐라 도우미가 26.4 에서 SuggestionContext 로 옮겨 갔다. 26.x 전용. */
final class Suggest {
    private Suggest() {}

    //? if >=26.4 {
    /*static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(Iterable<String> names, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.suggestions.SuggestionContext.suggest(names, b);
    }
    *///?} else if >=26.1 {
    /*static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(Iterable<String> names, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(names, b);
    }
    *///?}
}
