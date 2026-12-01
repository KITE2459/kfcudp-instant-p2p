package kfc.udp.core.hostlog;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 내가 본 책의 변화·사라짐 이력(메모리만)과 신고에 싣는 JSON. 게임에서 책을 읽는 것은 클라이언트의 {@code BookSnapshot}. */
public final class BookHistory {

    private static final int MAX_BOOKS = 40;
    private static final int MAX_PAGES_SENT = 12;
    private static final int MAX_PAGE_CHARS = 600;
    private static final int MAX_TOTAL_CHARS = 20_000;
    private static final int MAX_TITLE = 64;
    private static final int MAX_AUTHOR = 32;
    private static final double ENTITY_RADIUS_LIMIT = 64;
    private static final int MAX_PREV = 2;
    private static final int PREV_PAGES = 4;
    private static final int PREV_PAGE_CHARS = 300;
    private static final int MAX_TRACKED = 1500;
    private static final int MAX_GONE = 20;

    private BookHistory() {}

    private record PrevBook(long at, String hash, String kind, String title, String author, List<String> pages) {}

    private static final class Hist {
        String hash;
        long first;
        final List<PrevBook> prev = new ArrayList<>(); // 최신이 앞
    }

    private static final Map<String, Hist> history = new HashMap<>();
    public static void clear() {
        history.clear();
        lastSeen.clear();
        goneList.clear();
        lastDim = null;
    }

    /** 자리 이름 — 독서대는 차원+좌표, 나머지는 개체 UUID+칸. 같은 자리의 내용이 바뀌면 이전 내용이 기록에 남는다. */
    private static String keyOf(Book b) {
        return b.dim() != null ? b.src() + ":" + b.dim() + ":" + b.x() + "," + b.y() + "," + b.z() : b.src() + ":" + b.uuid() + ":" + b.slot();
    }

    /** 사라진 걸로 기록할 만큼 가까이 있던 책인가 — 시야 끝에서 그냥 멀어진 것까지 세지 않으려는 것이다. */
    private static boolean nearEnough(Book b) {
        if (b.src().equals("inv")) return true;
        return b.dist() <= (b.src().equals("lectern") ? 96 : ENTITY_RADIUS_LIMIT - 16);
    }

    public static void observe(List<Book> books, String dimNow, long now) {
        if (lastDim != null && dimNow != null && !lastDim.equals(dimNow)) { // 차원을 옮기면 전부 안 보이게 되지만 사라진 것이 아니다
            history.clear();
            lastSeen.clear();
        }
        lastDim = dimNow;
        for (Book b : books) {
            String key = keyOf(b), h = hash(b);
            Hist hs = history.get(key);
            if (hs == null) {
                if (history.size() >= MAX_TRACKED) continue;
                hs = new Hist();
                hs.hash = h;
                hs.first = now;
                history.put(key, hs);
                lastSeen.put(key, b);
            } else if (!hs.hash.equals(h)) {
                Book old = lastSeen.get(key);
                if (old != null) {
                    List<String> pg = new ArrayList<>();
                    for (int i = 0; i < Math.min(PREV_PAGES, old.pages().size()); i++) pg.add(clip(old.pages().get(i), PREV_PAGE_CHARS));
                    hs.prev.add(0, new PrevBook(now, hs.hash, old.kind(), clip(old.title(), MAX_TITLE), clip(old.author(), MAX_AUTHOR), pg));
                    while (hs.prev.size() > MAX_PREV) hs.prev.remove(hs.prev.size() - 1);
                }
                hs.hash = h;
            }
            lastSeen.put(key, b);
        }
        // 지난 훑기에는 있었는데 이번에는 없는 자리 — 사라진 책
        HashSet<String> present = new HashSet<>();
        for (Book b : books) present.add(keyOf(b));
        for (Iterator<Map.Entry<String, Hist>> it = history.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Hist> e = it.next();
            if (present.contains(e.getKey())) continue;
            Book last = lastSeen.remove(e.getKey());
            it.remove();
            if (last == null || !nearEnough(last)) continue;
            String moved = null;
            for (Book b : books) {
                if (hash(b).equals(e.getValue().hash)) {
                    moved = b.src();
                    break;
                }
            }
            if (last.src().equals("inv") && "inv".equals(moved)) continue; // 인벤토리 안에서 자리만 옮긴 것
            goneList.add(new Gone(now, last, moved));
            while (goneList.size() > MAX_GONE) goneList.remove(0);
        }
    }

    /** 자리별로 마지막에 본 책(바뀔 때 이전 내용을 꺼내려고). 기록과 같은 수명이다. */
    private static final Map<String, Book> lastSeen = new HashMap<>();

    /** 사라진 책 — 마지막으로 본 내용과 사라진 걸 안 시각, 같은 내용이 다른 자리에 있으면 그 출처(없으면 null). */
    private record Gone(long at, Book last, String movedTo) {}

    private static final List<Gone> goneList = new ArrayList<>();
    private static String lastDim = null;


    /** 게임에서 읽은 책 하나. src = lectern | frame | item | held | inv. */
    public record Book(String src, String dim, int x, int y, int z, String uuid, int slot, String kind, String title, String author, int gen,
                List<String> pages, double dist) {}

    /** 같은 책인지 비교하는 해시 — 종류·제목·작성자·모든 쪽(글만, 쪽마다 줄 끝 공백 제거). 세대(복사 횟수)는 뺀다. */
    public static String hash(Book b) {
        return Digests.bookHash(b.kind(), b.title(), b.author(), b.pages());
    }

    /** 책 한 권의 요약 JSON(방장 기록용): 종류·제목·작성자·전체 해시·앞쪽 글. 책이 아니면 빈 문자열. */
    public static String describe(Book b) {
        return Digests.bookJson(b.kind(), b.title(), b.author(), b.pages());
    }

    private static String clip(String s, int n) {
        return s == null ? "" : (s.length() > n ? s.substring(0, n) : s);
    }

    private static double sq(double v) {
        return v * v;
    }

    /** @return 서버로 보낼 책 목록 JSON — 월드에 없거나 실패하면 빈 배열 */
    public static JsonArray capture(List<Book> books, String dim, long now) {
        JsonArray out = new JsonArray();
        try {
            books.sort(Comparator.comparingDouble(Book::dist));
            observe(books, dim, now); // 방금 상태도 기록에 넣는다(신고 직전에 바뀐 글)
            int total = 0;
            for (int i = 0; i < Math.min(MAX_BOOKS, books.size()); i++) {
                Book b = books.get(i);
                JsonObject o = new JsonObject();
                o.addProperty("src", b.src());
                if (b.dim() != null) {
                    o.addProperty("d", b.dim());
                    o.addProperty("x", b.x());
                    o.addProperty("y", b.y());
                    o.addProperty("z", b.z());
                }
                if (b.uuid() != null) {
                    o.addProperty("u", b.uuid());
                    o.addProperty("slot", b.slot());
                }
                o.addProperty("kind", b.kind());
                o.addProperty("title", clip(b.title(), MAX_TITLE));
                o.addProperty("author", clip(b.author(), MAX_AUTHOR));
                o.addProperty("gen", b.gen());
                o.addProperty("dist", (int) b.dist());
                o.addProperty("n", b.pages().size());
                o.addProperty("h", hash(b));
                Hist hs = history.get(keyOf(b));
                if (hs != null) {
                    o.addProperty("first", hs.first);
                    if (!hs.prev.isEmpty()) {
                        JsonArray prev = new JsonArray();
                        for (PrevBook pb : hs.prev) {
                            JsonObject po = new JsonObject();
                            po.addProperty("t", pb.at());
                            po.addProperty("h", pb.hash());
                            po.addProperty("kind", pb.kind());
                            po.addProperty("title", pb.title());
                            po.addProperty("author", pb.author());
                            JsonArray pg = new JsonArray();
                            for (String t : pb.pages()) pg.add(t);
                            po.add("pages", pg);
                            prev.add(po);
                        }
                        o.add("prev", prev);
                    }
                }
                JsonArray pages = new JsonArray();
                for (int p = 0; p < Math.min(MAX_PAGES_SENT, b.pages().size()); p++) {
                    String t = clip(b.pages().get(p), MAX_PAGE_CHARS);
                    if ((total += t.length()) > MAX_TOTAL_CHARS) break;
                    pages.add(t);
                }
                o.add("pages", pages);
                out.add(o);
            }
            for (Gone g : goneList) { // 사라진 책: 마지막으로 본 내용(앞쪽만)
                Book b = g.last();
                JsonObject o = new JsonObject();
                o.addProperty("src", b.src());
                o.addProperty("gone", true);
                o.addProperty("at", g.at());
                if (g.movedTo() != null) o.addProperty("moved", g.movedTo());
                o.addProperty("kind", b.kind());
                o.addProperty("title", clip(b.title(), MAX_TITLE));
                o.addProperty("author", clip(b.author(), MAX_AUTHOR));
                o.addProperty("n", b.pages().size());
                o.addProperty("h", hash(b));
                JsonArray pages = new JsonArray();
                for (int p = 0; p < Math.min(PREV_PAGES, b.pages().size()); p++) pages.add(clip(b.pages().get(p), PREV_PAGE_CHARS));
                o.add("pages", pages);
                out.add(o);
            }
        } catch (Throwable t) { // 게임 구조가 예상과 다르면 책만 포기한다 — 신고 자체는 간다
            return new JsonArray();
        }
        return out;
    }

    /** 서버가 물은 책 위치마다 {@code reader} 가 읽은 책의 해시를 답한다. */
    public static JsonArray answer(JsonArray items, Function<JsonObject, Book> reader) {
        JsonArray out = new JsonArray();
        for (JsonElement e : items) {
            if (out.size() >= MAX_BOOKS) break;
            try {
                JsonObject it = e.getAsJsonObject();
                Book b = reader.apply(it);
                if (b == null) continue;
                JsonObject o = new JsonObject();
                o.addProperty("i", it.get("i").getAsInt());
                o.addProperty("h", hash(b));
                out.add(o);
            } catch (RuntimeException ignored) { // 이상한 항목은 건너뛴다
            }
        }
        return out;
    }

    public static String dimId(String s) {
        int i = s.lastIndexOf(" / ");
        if (i >= 0) s = s.substring(i + 3);
        int j = s.indexOf(']');
        return j >= 0 ? s.substring(0, j) : s;
    }

    public static String normTitle(String s) {
        return s == null ? "" : s.strip();
    }

}
