import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * ChatShield(모드의 실시간 보호 규칙)가 tools/shield-cases.json 의 모든 사례와 맞는지 확인한다 — 게임 없이 돈다. 하나라도 어긋나면 0 이 아닌 값으로 끝난다.
 * 실행(저장소 루트에서, 먼저 `./gradlew :core:compileJava` (사례 확인만이면 `./gradlew :core:test` 로 충분하다)):
 *   java -cp "src/core/build/classes/java/main;<gson.jar>" tools/ShieldCheck.java [사례파일] [추가 말뭉치 줄파일...]
 * 추가 말뭉치(한 줄에 한 문장)를 주면 "걸리면 안 되는 보통 대화"로 보고 걸린 줄을 전부 출력한다 — 오탐 점검용.
 */
public class ShieldCheck {
    public static void main(String[] args) throws Exception {
        Path cases = Path.of(args.length > 0 ? args[0] : "tools/shield-cases.json");
        int bad = 0, n = 0;
        for (JsonElement e : JsonParser.parseString(Files.readString(cases)).getAsJsonObject().getAsJsonArray("cases")) {
            String t = e.getAsJsonObject().get("t").getAsString();
            String expect = e.getAsJsonObject().get("expect").getAsString();
            String got = kfc.udp.core.chatguard.ChatShield.check(t);
            n++;
            if (!(got == null ? "" : got).equals(expect)) {
                bad++;
                System.out.println("어긋남: [" + t + "] 기대=" + expect + " 실제=" + (got == null ? "" : got));
            }
        }
        System.out.println("사례 " + n + "개, 어긋남 " + bad + "개");
        int hits = 0, lines = 0;
        for (int i = 1; i < args.length; i++) {
            for (String line : Files.readAllLines(Path.of(args[i]))) {
                lines++;
                String got = kfc.udp.core.chatguard.ChatShield.check(line);
                if (got != null) {
                    hits++;
                    System.out.println("말뭉치에서 걸림(" + got + "): " + line);
                }
            }
        }
        if (args.length > 1) System.out.println("말뭉치 " + lines + "줄, 걸린 줄 " + hits + "개");
        System.exit(bad == 0 ? 0 : 1);
    }
}
