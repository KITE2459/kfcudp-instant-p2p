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

    public static String signalingKey(boolean up, String reason) {
        return P + (up ? "signaling_recovered"
                : "426".equals(reason) ? "host_outdated"
                : "403".equals(reason) ? "host_restricted"
                : "401".equals(reason) ? "host_need_premium"
                : "signaling_unreachable");
    }

    /** 방 열기 실패의 예외 메시지(HTTP 상태가 들어 있다). */
    public static String startFailureKey(String message) {
        String m = String.valueOf(message);
        return P + (m.contains(" 401") ? "host_need_premium"
                : m.contains(" 426") ? "host_outdated"
                : m.contains(" 403") ? "host_restricted" : "host_failed");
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
