package kfc.udp.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** tools/compat-cases.txt 의 common 사례(1.8 이후 호환 규칙)가 이 모드의 규칙과 맞는지 — 같은 파일을 서버(Go)와 minor/ 모드도 읽는다. 규칙을 바꾸면 그 파일과 세 곳을 같이 고친다. */
class PublicRoomIdsCasesTest {

    @Test
    void common_사례가_모두_맞는다() throws Exception {
        Path cases = Path.of(System.getProperty("repo.root"), "tools", "compat-cases.txt");
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (String line : Files.readAllLines(cases)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\s+");
            assertEquals(4, p.length, "줄 모양이 틀렸다: " + line);
            if (!p[0].equals("common")) continue;
            n++;
            if (!PublicRoomIds.compatVersion(p[1]).equals(p[2])) bad.add(p[1] + " 기준 " + PublicRoomIds.compatVersion(p[1]) + " ≠ " + p[2]);
            if (!PublicRoomIds.versionTag(p[1]).equals(p[3])) bad.add(p[1] + " 태그 " + PublicRoomIds.versionTag(p[1]) + " ≠ " + p[3]);
        }
        assertTrue(n >= 5, "common 사례가 너무 적다: " + n);
        assertTrue(bad.isEmpty(), "어긋난 사례: " + bad);
    }
}
