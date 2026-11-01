package kfc.udp.client.signaling;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 서버가 접속을 거절하면서 붙이는 사유(헤더 X-Reject, X-Reject-Until)를 사용자 언어의 안내로 바꾼다. 웹소켓 핸드셰이크 실패 메시지에
 * {@code reject=<코드> until=<unix초>} 꼴로 실려 온다({@link WebSocketClient}). 제재는 이유를 알 수 있어야 억울한 사람이 이의를 낼 수 있다 —
 * 관리자가 적은 메모 같은 내용은 서버가 보내지 않으므로 여기에도 없다.
 */
public final class Reject {

    private static final Pattern CODE = Pattern.compile("reject=([a-z-]{1,24})");
    private static final Pattern UNTIL = Pattern.compile("until=(\\d{1,12})");

    private Reject() {}

    /** 메시지 속 거절 사유 코드, 없으면 null. */
    public static String code(String message) {
        if (message == null) return null;
        Matcher m = CODE.matcher(message);
        return m.find() ? m.group(1) : null;
    }

    /** 임시 제재가 풀리는 시각(unix 초), 없으면 0. */
    public static long untilSec(String message) {
        if (message == null) return 0;
        Matcher m = UNTIL.matcher(message);
        return m.find() ? Long.parseLong(m.group(1)) : 0;
    }

    /** 번역 키(모드 lang 의 {@code err.reject.<코드>}) — 모르는 코드는 일반 거절 안내. */
    public static String key(String code) {
        return switch (code) {
            case "banned", "no-host-perm", "no-public", "host-blocked", "net-full", "too-many-rooms", "too-old", "unofficial", "cooldown", "java-old", "need-consent-host", "need-consent-join" -> "err.reject." + code;
            default -> "err.refused";
        };
    }

    /** 접속 실패 메시지에서 사용자에게 보일 안내를 만든다 — 사유 코드가 없으면 null(기존 처리로 넘어간다). */
    public static String message(String failure) {
        String code = code(failure);
        if (code == null) return null;
        if (code.startsWith("need-consent-")) { kfc.udp.client.gui.PublicConsent.forget("host"); kfc.udp.client.gui.PublicConsent.forget("join"); } // 이 PC 의 기록을 지워, 두 화면에 들어갈 때 동의서가 다시 뜬다
        String text = L10n.t(key(code));
        long until = untilSec(failure);
        if (until > 0) text += " " + L10n.t("err.reject.until").replace("%s", java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")
                .format(java.time.Instant.ofEpochSecond(until).atZone(java.time.ZoneId.systemDefault())));
        return text;
    }
}
