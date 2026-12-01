package kfc.udp.core.hostlog;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HostEventLogTest {

    private final List<String> sent = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void 연결() {
        TestEnv.install();
        sent.clear();
        HostEventLog.setActive(() -> true);
        HostEventLog.setSink(sent::add);
    }

    @AfterEach
    void 되돌리기() {
        HostEventLog.setActive(() -> false);
    }

    private JsonObject last() {
        assertFalse(sent.isEmpty(), "아무것도 안 보냈다");
        return JsonParser.parseString(sent.get(sent.size() - 1)).getAsJsonObject();
    }

    @Test
    void 입장과_퇴장() {
        HostEventLog.join("uuid-1", "Alice");
        JsonObject j = last();
        assertEquals("join", j.get("k").getAsString());
        assertEquals("uuid-1", j.get("by").getAsString());
        assertEquals("Alice", j.get("nick").getAsString());
        HostEventLog.leave("uuid-1", "Alice");
        assertEquals("leave", last().get("k").getAsString());
    }

    @Test
    void 방이_활성이_아니면_보내지_않는다() {
        HostEventLog.setActive(() -> false);
        HostEventLog.join("u", "n");
        assertTrue(sent.isEmpty());
    }

    @Test
    void 닉네임은_32자로_자른다() {
        HostEventLog.join("u", "x".repeat(100));
        assertEquals(32, last().get("nick").getAsString().length());
    }

    @Test
    void 채팅은_막힌_줄을_표시한다() {
        HostEventLog.chat("u", "Alice", "안녕", false);
        assertEquals("chat", last().get("k").getAsString());
        assertEquals("안녕", last().get("msg").getAsString());
        assertFalse(last().has("blocked") && last().get("blocked").getAsBoolean());
        HostEventLog.chat("u", "Alice", "나쁜말", true);
        assertTrue(last().get("blocked").getAsBoolean());
    }

    @Test
    void 빈_채팅은_무시한다() {
        HostEventLog.chat("u", "Alice", "   ", false);
        HostEventLog.chat("u", "Alice", null, false);
        assertTrue(sent.isEmpty());
    }

    @Test
    void 채팅은_분당_한도가_있다() {
        for (int i = 0; i < 300; i++) HostEventLog.chat("u", "Alice", "줄 " + i, false);
        assertTrue(sent.size() <= 120, "한도 120 을 넘었다: " + sent.size());
        assertTrue(sent.size() >= 100, "너무 적게 보냈다: " + sent.size());
    }

    @Test
    void 프록시가_전달한_기록은_종류와_보낸_사람을_검사한다() {
        HostEventLog.forward("{\"k\":\"chat\",\"by\":\"u\",\"msg\":\"hi\"}");
        assertEquals(1, sent.size());
        HostEventLog.forward("{\"k\":\"unknown-kind\",\"by\":\"u\"}"); // 모르는 종류
        HostEventLog.forward("{\"k\":\"chat\"}");                      // 보낸 사람 없음
        HostEventLog.forward("이건 json 이 아니다");
        assertEquals(1, sent.size(), "이상한 입력은 버린다");
    }
}
