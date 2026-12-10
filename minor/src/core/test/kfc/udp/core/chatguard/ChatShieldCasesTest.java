package kfc.udp.core.chatguard;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** tools/shield-cases.json 의 모든 사례가 ChatShield 와 맞는지 — 규칙을 늘릴 때 사례도 같이 늘려야 한다(오탐 0). */
class ChatShieldCasesTest {

    @Test
    void 모든_사례가_맞는다() throws Exception {
        Path cases = Path.of(System.getProperty("repo.root"), "tools", "shield-cases.json");
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (JsonElement e : JsonParser.parseString(Files.readString(cases)).getAsJsonObject().getAsJsonArray("cases")) {
            String t = e.getAsJsonObject().get("t").getAsString();
            String expect = e.getAsJsonObject().get("expect").getAsString();
            String got = ChatShield.check(t);
            n++;
            if (!(got == null ? "" : got).equals(expect)) bad.add("[" + t + "] 기대=" + expect + " 실제=" + got);
        }
        assertTrue(n > 0, "사례가 비었다");
        assertTrue(bad.isEmpty(), "어긋난 사례 " + bad.size() + "/" + n + ": " + bad);
    }

    @Test
    void 보통_대화는_걸리지_않는다() {
        assertNull(ChatShield.check("안녕 오늘 같이 광산 갈래?"));
        assertNull(ChatShield.check("diamond pickaxe is ready"));
    }
}
