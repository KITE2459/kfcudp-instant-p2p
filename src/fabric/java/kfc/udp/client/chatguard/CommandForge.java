package kfc.udp.client.chatguard;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.CommandContextBuilder;


/**
 * {@code /execute as <방장> run op …} 처럼 명령을 다른 개체로 감싸 실행하는 우회를 읽는 도구.
 * 우리 방장 전용 명령(op·ban·kick·admit…)은 "명령을 실행한 개체가 방장인가"로 판단하는데, "명령어 허용"이 켜진 방에서는 접속자도 {@code /execute as} 를 쓸 수 있어
 * 방장 행세로 이 명령을 부를 수 있었다. 서버가 명령을 받는 입구(ChatGuardCommandMixin)에서 <b>처음 명령을 낸 사람</b>과 <b>실제로 실행될 명령</b>을 같이 본다.
 * 같은 이유로 {@code /execute … run say} 로 감싼 채팅성 명령도 채팅과 같은 규칙(도배·보호 규칙)을 거친다. 게임 타입을 쓰지 않는다(Brigadier 만).
 */
public final class CommandForge {

    private CommandForge() {}

    /** execute 로 감싸졌으면 그 안쪽(실제로 실행될) 명령 줄, 아니면 원문. */
    public static String effective(ParseResults<?> pr, String command) {
        CommandContextBuilder<?> last = pr.getContext().getLastChild();
        if (last == pr.getContext() || last.getNodes().isEmpty()) return command;
        int start = last.getNodes().get(0).getRange().getStart();
        String full = pr.getReader().getString();
        return start >= 0 && start < full.length() ? full.substring(start) : command;
    }

    /** 26.4 판 — 파싱 결과가 {@code ParseResults} 가 아니라 풀어낸 {@code ContextChain} 으로만 온다. 규칙은 {@link #effective(ParseResults, String)} 와 같다. */
    public static String effective(com.mojang.brigadier.context.ContextChain<?> chain, String command) {
        com.mojang.brigadier.context.ContextChain<?> tail = chain;
        while (tail.nextStage() != null) tail = tail.nextStage(); // 마지막 단계 = 실제로 실행될 명령
        com.mojang.brigadier.context.CommandContext<?> last = tail.getTopContext();
        if (last == chain.getTopContext() || last.getNodes().isEmpty()) return command;
        int start = last.getNodes().get(0).getRange().getStart();
        String full = last.getInput();
        return start >= 0 && start < full.length() ? full.substring(start) : command;
    }

    /** 가장 안쪽 명령이 실행될 때의 소스(감싸지 않았으면 처음 소스와 같다). */
    public static Object lastSource(ParseResults<?> pr) {
        return pr.getContext().getLastChild().getSource();
    }

}
