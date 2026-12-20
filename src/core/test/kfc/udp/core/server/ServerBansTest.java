package kfc.udp.core.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBansTest {
    @TempDir Path dir;

    private List<String> read(String json) throws Exception {
        Path f = dir.resolve("banned-players.json");
        Files.writeString(f, json);
        return ServerBans.uuids(f, OffsetDateTime.parse("2026-12-20T12:00:00+09:00"));
    }

    @Test
    void 영구_밴과_아직_안_끝난_밴만_싣는다() throws Exception {
        List<String> got = read("""
                [{"uuid":"A15A7E4F-3685-4378-A96C-E32092C881CE","name":"a","expires":"forever"},
                 {"uuid":"22ac0bda-5d01-42cb-9537-bfd1391a99b3","name":"b","expires":"2027-01-01 00:00:00 +0900"},
                 {"uuid":"00000000-0000-4000-8000-000000000001","name":"c","expires":"2026-12-01 00:00:00 +0900"}]""");
        assertEquals(List.of("a15a7e4f-3685-4378-a96c-e32092c881ce", "22ac0bda-5d01-42cb-9537-bfd1391a99b3"), got); // 대문자도 소문자로
    }

    @Test
    void 깨진_줄은_건너뛰고_나머지를_싣는다() throws Exception {
        assertEquals(List.of("22ac0bda-5d01-42cb-9537-bfd1391a99b3"),
                read("[{\"uuid\":\"zzz\"},{\"name\":\"x\"},{\"uuid\":\"22ac0bda-5d01-42cb-9537-bfd1391a99b3\"}]"));
    }

    @Test
    void 파일이_없거나_깨졌으면_빈_목록이다() throws Exception {
        assertEquals(List.of(), ServerBans.uuids(dir.resolve("none.json"), OffsetDateTime.now()));
        assertEquals(List.of(), read("{not json"));
        assertEquals(List.of(), read("{}"));
    }
}
