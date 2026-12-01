package kfc.udp.core.hostlog;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 내가 본 간판의 변화 이력(메모리만)과 신고에 싣는 JSON. 게임에서 간판을 읽는 것은 클라이언트의 {@code SignSnapshot}. */
public final class SignHistory {

    private static final int MAX_SIGNS = 200;
    private static final int MAX_TEXT = 256;
    private static final int MAX_PREV = 3;
    private static final int MAX_TRACKED = 3000;
    /** 방장 모드가 돌려줄 답의 크기 상한 — 서버가 방장에게서 받는 메시지 한도(64KB) 아래로. */
    private static final int MAX_REPLY_BYTES = 48 << 10;

    private SignHistory() {}

    /** 월드의 그 위치에서 읽은 간판 글(없으면 null). */
    public interface Reader {
        String read(String dim, int x, int y, int z);
    }

    /** 게임에서 읽은 간판 하나. key = 차원+좌표. */
    public record Raw(String key, String dim, String text, int x, int y, int z) {}

    private record Prev(long at, String text) {}

    private static final class Hist {
        String text;
        long first;
        final List<Prev> prev = new ArrayList<>(); // 최신이 앞
    }

    private static final Map<String, Hist> history = new HashMap<>();

    public static void clear() {
        history.clear();
    }

    /** 지금 로드된 간판을 훑어 변화를 기록한다. */
    public static void observe(List<Raw> raws, long now) {
        for (Raw r : raws) {
            Hist h = history.get(r.key());
            if (h == null) {
                if (history.size() >= MAX_TRACKED) continue;
                h = new Hist();
                h.text = r.text();
                h.first = now;
                history.put(r.key(), h);
            } else if (!h.text.equals(r.text())) {
                h.prev.add(0, new Prev(now, h.text)); // 바뀌기 전 글과 바뀐 시각
                while (h.prev.size() > MAX_PREV) h.prev.remove(h.prev.size() - 1);
                h.text = r.text();
            }
        }
    }

    /** @return 서버로 보낼 {@code [{text, dist, d, x, y, z, first?, prev?[{t,text}]}]} — 월드에 없거나 실패하면 빈 배열 */
    public static JsonArray capture(List<Raw> raws, double[] me, long now) {
        JsonArray out = new JsonArray();
        try {
            raws.sort(Comparator.comparingDouble(r -> sq(r.x() - me[0]) + sq(r.y() - me[1]) + sq(r.z() - me[2])));
            observe(raws, now); // 방금 상태도 기록에 넣는다(신고 직전에 바뀐 글)
            for (int i = 0; i < Math.min(MAX_SIGNS, raws.size()); i++) {
                Raw r = raws.get(i);
                JsonObject o = new JsonObject();
                o.addProperty("text", r.text());
                o.addProperty("dist", (int) Math.sqrt(sq(r.x() - me[0]) + sq(r.y() - me[1]) + sq(r.z() - me[2])));
                o.addProperty("d", r.dim());
                o.addProperty("x", r.x());
                o.addProperty("y", r.y());
                o.addProperty("z", r.z());
                Hist h = history.get(r.key());
                if (h != null) {
                    o.addProperty("first", h.first);
                    if (!h.prev.isEmpty()) {
                        JsonArray prev = new JsonArray();
                        for (Prev p : h.prev) {
                            JsonObject po = new JsonObject();
                            po.addProperty("t", p.at());
                            po.addProperty("text", p.text());
                            prev.add(po);
                        }
                        o.add("prev", prev);
                    }
                }
                out.add(o);
            }
        } catch (Throwable t) { // 게임 구조가 예상과 다르면 간판만 포기한다 — 신고 자체는 간다
            return new JsonArray();
        }
        return out;
    }

    /** 서버가 물은 간판 위치마다 {@code reader} 가 읽은 글을 답한다. */
    public static JsonArray answer(JsonArray items, Reader reader) {
        JsonArray out = new JsonArray();
        int bytes = 0;
        for (JsonElement e : items) {
            if (out.size() >= MAX_SIGNS) break;
            try {
                JsonObject it = e.getAsJsonObject();
                String t = reader.read(it.get("d").getAsString(), it.get("x").getAsInt(), it.get("y").getAsInt(), it.get("z").getAsInt());
                if (t == null) continue;
                if ((bytes += t.length() * 3 + 24) > MAX_REPLY_BYTES) break; // 한글은 UTF-8 로 3바이트
                JsonObject o = new JsonObject();
                o.addProperty("i", it.get("i").getAsInt());
                o.addProperty("text", t);
                out.add(o);
            } catch (RuntimeException ignored) { // 이상한 항목은 건너뛴다
            }
        }
        return out;
    }

    /** 차원 이름을 "minecraft:overworld" 꼴로 맞춘다 — 버전마다 ResourceKey 의 문자열 모양이 달라("ResourceKey[minecraft:dimension / minecraft:overworld]") 신고자와 방장이 같은 말을 쓰게. */
    public static String dimId(String s) {
        int i = s.lastIndexOf(" / ");
        if (i >= 0) s = s.substring(i + 3);
        int j = s.indexOf(']');
        return j >= 0 ? s.substring(0, j) : s;
    }

    private static double sq(double v) {
        return v * v;
    }

    public static String clip(String s) {
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

}
