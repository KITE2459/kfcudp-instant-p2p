package kfc.udp.core.hostlog;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SnapshotHistoryTest {

    @BeforeEach
    void 준비() {
        SignHistory.clear();
        BookHistory.clear();
    }

    private static List<SignHistory.Raw> signs(String text) {
        return new ArrayList<>(List.of(new SignHistory.Raw("o:1,2,3", "o", text, 1, 2, 3)));
    }

    private static List<BookHistory.Book> books(String page) {
        return new ArrayList<>(List.of(new BookHistory.Book("lectern", "o", 1, 2, 3, null, 0, "writable", "", "", 0, List.of(page), 5)));
    }

    @Test
    void 간판은_바뀌기_전_글을_함께_싣는다() {
        SignHistory.observe(signs("처음"), 100);
        JsonObject o = SignHistory.capture(signs("나중"), new double[]{1, 2, 3}, 200).get(0).getAsJsonObject();
        assertEquals("나중", o.get("text").getAsString());
        assertEquals(100, o.get("first").getAsLong());
        assertEquals("처음", o.getAsJsonArray("prev").get(0).getAsJsonObject().get("text").getAsString());
    }

    @Test
    void 책의_변화와_사라짐을_기록한다() {
        BookHistory.observe(books("a"), "o", 100);
        BookHistory.observe(books("b"), "o", 200);
        JsonObject o = BookHistory.capture(books("b"), "o", 300).get(0).getAsJsonObject();
        assertEquals(1, o.getAsJsonArray("prev").size());
        JsonArray after = BookHistory.capture(new ArrayList<>(), "o", 400);
        assertTrue(after.get(0).getAsJsonObject().get("gone").getAsBoolean());
    }

    @Test
    void 차원을_옮긴_것은_사라짐이_아니다() {
        BookHistory.observe(books("a"), "o", 100);
        assertEquals(0, BookHistory.capture(new ArrayList<>(), "nether", 200).size());
    }

    @Test
    void 방장의_답은_읽은_항목만() {
        JsonArray ask = new JsonArray();
        for (int i = 0; i < 2; i++) {
            JsonObject it = new JsonObject();
            it.addProperty("i", i);
            it.addProperty("d", "o");
            it.addProperty("x", i);
            it.addProperty("y", 0);
            it.addProperty("z", 0);
            ask.add(it);
        }
        JsonArray out = SignHistory.answer(ask, (d, x, y, z) -> x == 1 ? "글" : null);
        assertEquals(1, out.size());
        assertEquals(1, out.get(0).getAsJsonObject().get("i").getAsInt());
        assertEquals("minecraft:overworld", SignHistory.dimId("ResourceKey[minecraft:dimension / minecraft:overworld]"));
    }
}
