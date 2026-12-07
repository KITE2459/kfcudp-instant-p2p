package kfc.udp.core.server;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProxyOutboxTest {

    @Test
    void 못_보낸_건은_남고_성공한_것만_빠진다() {
        ProxyOutbox o = new ProxyOutbox();
        o.add("{\"k\":\"chat\",\"n\":1}");
        o.add("{\"k\":\"cmd\"}");
        o.drain(m -> false); // 듣는 연결이 없다
        assertEquals(2, o.size());
        List<String> got = new ArrayList<>();
        o.drain(m -> got.size() < 1 && got.add(m)); // 하나만 보내고 막힘
        assertEquals(1, o.size());
        o.drain(got::add);
        assertEquals(0, o.size());
        assertEquals(2, got.size());
    }

    @Test
    void 인원_보고는_최신_하나만_두고_먼저_나간다() {
        ProxyOutbox o = new ProxyOutbox();
        o.add(ProxyCounts.message(1));
        o.add("{\"k\":\"chat\"}");
        o.add(ProxyCounts.message(3));
        List<String> got = new ArrayList<>();
        o.drain(got::add);
        assertEquals(List.of(ProxyCounts.message(3), "{\"k\":\"chat\"}"), got);
    }

    @Test
    void 대기열은_500건을_넘지_않는다() {
        ProxyOutbox o = new ProxyOutbox();
        for (int i = 0; i < 600; i++) o.add("{\"k\":\"chat\",\"i\":" + i + "}");
        assertEquals(ProxyOutbox.MAX, o.size());
    }
}
