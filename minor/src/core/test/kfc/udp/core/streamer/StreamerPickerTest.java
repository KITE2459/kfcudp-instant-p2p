package kfc.udp.core.streamer;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import kfc.udp.core.TestEnv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StreamerPickerTest {

    @BeforeEach
    void 준비() {
        TestEnv.install();
    }

    @Test
    void 결과_뒤에_직접_입력_줄_같은_이름이면_없다() {
        List<StreamerPicker.Row> rows = StreamerPicker.rows("@kite", List.of());
        assertEquals(1, rows.size());
        assertTrue(rows.get(0).direct());
        assertTrue(StreamerPicker.rows("  ", List.of()).isEmpty());
    }

    @Test
    void 이미_넣은_줄은_건너뛰며_돈다() {
        List<StreamerPicker.Row> rows = List.of(new StreamerPicker.Row("a", null, 0, false), new StreamerPicker.Row("b", null, 0, false), new StreamerPicker.Row("c", null, 0, false));
        assertEquals(1, StreamerPicker.first(rows, "a"::equals));
        assertEquals(2, StreamerPicker.move(rows, "b"::equals, 0, 1));
        assertEquals(2, StreamerPicker.move(rows, "b"::equals, 0, -1));
        assertEquals(0, StreamerPicker.move(rows, "b"::equals, -1, 1));
        assertEquals(-1, StreamerPicker.first(rows, n -> true));
    }
}
