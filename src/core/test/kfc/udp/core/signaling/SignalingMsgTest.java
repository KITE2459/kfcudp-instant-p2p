package kfc.udp.core.signaling;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SignalingMsgTest {

    @Test
    void 필드를_꺼낸다() {
        String json = "{\"current\":\"1.7.5\",\"n\":3,\"obj\":{\"a\":\"b\"}}";
        assertEquals("1.7.5", SignalingMsg.field(json, "current"));
        assertEquals("3", SignalingMsg.field(json, "n"));
        assertNull(SignalingMsg.field(json, "none"));
        assertEquals("b", SignalingMsg.field(SignalingMsg.object(json, "obj"), "a"));
    }

    @Test
    void 맨_위_키_여부() {
        assertTrue(SignalingMsg.has("{\"description\":{}}", "description"));
        assertFalse(SignalingMsg.has("{\"x\":{\"description\":1}}", "description"));
        assertFalse(SignalingMsg.has("not json", "description"));
    }

    @Test
    void 깨진_입력은_널을_준다() {
        assertNull(SignalingMsg.field("", "a"));
        assertNull(SignalingMsg.field("{", "a"));
        assertNull(SignalingMsg.object("[]", "a"));
    }

    @Test
    void 설명과_후보_메시지_모양() {
        String d = SignalingMsg.description("answer", "sdp-text");
        assertEquals("answer", SignalingMsg.field(SignalingMsg.object(d, "description"), "type"));
        assertEquals("sdp-text", SignalingMsg.field(SignalingMsg.object(d, "description"), "spd"));
        String c = SignalingMsg.candidate("candidate:1 udp 1 1.2.3.4 5 typ host", "0");
        assertTrue(SignalingMsg.has(c, "candidate"));
    }
}
