package kfc.udp.core.chatguard;

import java.util.Locale;
import java.util.Set;

/** 명령 줄에서 명령 이름을 읽고 종류를 가린다. */
public final class CommandNames {

    private static final Set<String> PRIVILEGED = Set.of(
            "op", "deop", "admit", "deny", "unadmit", "ban", "ban-ip", "pardon", "pardon-ip", "kick", "whitelist");

    private CommandNames() {}

    /** 앞의 "/"·"minecraft:" 를 뗀 소문자 명령 이름. */
    public static String head(String command) {
        String c = command.strip();
        if (c.startsWith("/")) c = c.substring(1);
        int sp = c.indexOf(' ');
        String head = (sp < 0 ? c : c.substring(0, sp)).toLowerCase(Locale.ROOT);
        return head.startsWith("minecraft:") ? head.substring("minecraft:".length()) : head;
    }

    /** 방장 전용으로 취급하는 명령인가. */
    public static boolean isPrivileged(String command) {
        return PRIVILEGED.contains(head(command));
    }
}
