package kfc.udp.core.server;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ProxyCountsTest {

    @Test
    void 백엔드_보고가_프록시가_아는_수보다_크면_보고를_쓴다() {
        ProxyCounts c = new ProxyCounts();
        assertTrue(c.accept("paper1", ProxyCounts.message(3), 1000));
        assertEquals(3, c.count("paper1", 1, 2000)); // 다른 프록시로 들어온 2명까지
        assertEquals(1, c.count("paper2", 1, 2000)); // 보고 없는 백엔드는 프록시가 아는 대로
    }

    @Test
    void 보고가_한_박자_늦어도_프록시가_아는_사람보다_줄지_않는다() {
        ProxyCounts c = new ProxyCounts();
        c.accept("p", ProxyCounts.message(1), 0);
        assertEquals(2, c.count("p", 2, 1000));
    }

    @Test
    void 오래된_보고는_버린다() {
        ProxyCounts c = new ProxyCounts();
        c.accept("p", ProxyCounts.message(5), 0);
        assertEquals(5, c.reported("p", ProxyCounts.FRESH_MS));
        assertEquals(0, c.reported("p", ProxyCounts.FRESH_MS + 1));
    }

    @Test
    void 이상한_값은_받지_않거나_범위를_자른다() {
        ProxyCounts c = new ProxyCounts();
        assertFalse(c.accept("p", "not json", 0));
        assertFalse(c.accept("p", "{\"k\":\"chat\",\"n\":3}", 0));
        assertFalse(c.accept("p", "{\"k\":\"count\"}", 0));
        assertTrue(c.accept("p", "{\"k\":\"count\",\"n\":99999}", 0));
        assertEquals(1000, c.reported("p", 1));
        assertTrue(c.accept("p", "{\"k\":\"count\",\"n\":-4}", 0));
        assertEquals(0, c.reported("p", 1));
    }
}
