package kfc.udp.core.hostlog;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 방장 기록에 실리는 책·표지판 글의 모양 — 클라이언트(BookSnapshot·SignSnapshot)와 서버 어댑터가 <b>같은 해시·같은 문자열</b>을 만들어야 접속자가 올린 증거와
 * 방장 기록이 서로 맞는다. 게임 타입을 쓰지 않는다(각 어댑터가 게임에서 글을 꺼내 넘긴다).
 */
public final class Digests {

    private Digests() {}

    public static final int MAX_TITLE = 64;
    public static final int MAX_AUTHOR = 32;
    public static final int PREV_PAGES = 4;
    public static final int PREV_PAGE_CHARS = 300;
    /** 표지판 글 상한(SignSnapshot.MAX_TEXT 와 같다). */
    public static final int MAX_SIGN_TEXT = 256;

    /** 같은 책인지 비교하는 해시 — 종류·제목·작성자·모든 쪽(글만, 쪽마다 줄 끝 공백 제거). 세대(복사 횟수)는 뺀다. */
    public static String bookHash(String kind, String title, String author, List<String> pages) {
        StringBuilder sb = new StringBuilder();
        sb.append(kind).append('\n').append(title).append('\n').append(author);
        for (String p : pages) sb.append('\u0001').append(p.replace("\r\n", "\n").stripTrailing());
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte x : d) hex.append(String.format("%02x", x));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 책 한 권의 요약 JSON(방장 기록용): 종류(writable|written)·제목·작성자·전체 해시·앞쪽 글. */
    public static String bookJson(String kind, String title, String author, List<String> pages) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", kind);
        o.addProperty("title", clip(title, MAX_TITLE));
        o.addProperty("author", clip(author, MAX_AUTHOR));
        o.addProperty("h", bookHash(kind, title, author, pages));
        o.addProperty("n", pages.size());
        JsonArray arr = new JsonArray();
        for (int p = 0; p < Math.min(PREV_PAGES, pages.size()); p++) arr.add(clip(pages.get(p), PREV_PAGE_CHARS));
        o.add("pages", arr);
        return o.toString();
    }

    /** 표지판 글 — 앞·뒤 면의 비지 않은 줄(앞뒤 공백 제거)을 " / " 로 이은 것. 비었으면 null. */
    public static String signText(Iterable<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            String s = l == null ? "" : l.trim();
            if (!s.isEmpty()) sb.append(sb.length() > 0 ? " / " : "").append(s);
        }
        return sb.length() == 0 ? null : clip(sb.toString(), MAX_SIGN_TEXT);
    }

    static String clip(String s, int n) {
        return s == null ? "" : (s.length() > n ? s.substring(0, n) : s);
    }
}
