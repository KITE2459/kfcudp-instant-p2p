package kfc.udp.core.room;

import kfc.udp.core.Reject;

/** 시그널링 서버·전송이 알려 온 상태를 방장에게 보여 줄 번역 키로 바꾼다. */
public final class HostNotices {

    private static final String P = "instant-p2p.msg.";

    private HostNotices() {}

    /** 서버가 알려 준 거절 사유("reject:코드[:기한]")의 안내문. 거절 사유가 아니면 null. */
    public static String rejectText(boolean up, String reason) {
        if (up || reason == null || !reason.startsWith("reject:")) return null;
        String[] p = reason.split(":");
        return Reject.message("reject=" + p[1] + (p.length > 2 ? " until=" + p[2] : ""));
    }

    public static String signalingKey(boolean up, String reason, String authFailure) {
        return P + (up ? "signaling_recovered"
                : "426".equals(reason) ? "host_outdated"
                : "403".equals(reason) ? "host_restricted"
                : "401".equals(reason) ? unauthorized(authFailure)
                : "signaling_unreachable");
    }

    /** 방 열기 실패 — 예외(메시지에 HTTP 상태가 들어 있다)와 계정 확인 실패 종류({@code SessionAuth.failure})로 안내를 고른다. */
    public static String startFailureKey(Throwable e, String authFailure) {
        String m = String.valueOf(e.getMessage());
        if (m.contains(" 401")) return P + unauthorized(authFailure);
        if (m.contains(" 426")) return P + "host_outdated";
        if (m.contains(" 403")) return P + "host_restricted";
        if (m.contains("HTTP/1.1 5")) return P + "host_server_error";
        boolean unreachable = e instanceof java.net.ConnectException || e instanceof java.net.UnknownHostException
                || e instanceof java.net.SocketTimeoutException || e instanceof java.net.NoRouteToHostException
                || e instanceof javax.net.ssl.SSLException;
        return P + (unreachable ? "host_unreachable" : "host_failed");
    }

    /** 401(토큰 없음·거절)의 진짜 이유 — 토큰을 못 받은 까닭에 따라. */
    private static String unauthorized(String authFailure) {
        if (authFailure == null) return "host_need_premium";
        return switch (authFailure) {
            case "relogin" -> "host_relogin";
            case "mojang" -> "host_mojang_down";
            case "server" -> "host_server_error";
            case "network" -> "host_unreachable";
            case "blocked" -> "host_restricted";
            default -> "host_need_premium";
        };
    }

    /** 서버 알림 코드의 안내 키. 안내할 것이 없으면 null("update" 는 호출하는 쪽이 따로 다룬다). */
    public static String noticeKey(String notice) {
        if (notice == null) return null;
        return switch (notice) {
            case "unsigned" -> P + "unsigned_unlisted";
            case "title" -> P + "title_blocked";
            case "quarantine" -> P + "room_quarantined";
            case "nolog" -> P + "room_nolog";
            default -> null;
        };
    }
}
