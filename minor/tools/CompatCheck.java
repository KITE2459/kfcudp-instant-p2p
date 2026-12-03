import java.nio.file.Files;
import java.nio.file.Path;

/**
 * minor/ 모드(1.7.4.x 줄)의 공방 호환 규칙이 tools/compat-cases.txt 의 minor_line 사례와 맞는지 확인한다 — 게임 없이 돈다. 어긋나면 0 이 아닌 값으로 끝난다.
 * 같은 파일을 루트 모드(core 시험)와 서버(Go 시험)도 읽는다.
 * 실행(minor/ 에서, 먼저 `./gradlew :core:compileJava`):  java -cp core/build/classes/java/main tools/CompatCheck.java [사례파일]
 */
public class CompatCheck {
    public static void main(String[] args) throws Exception {
        Path cases = Path.of(args.length > 0 ? args[0] : "../tools/compat-cases.txt");
        int bad = 0, n = 0;
        for (String line : Files.readAllLines(cases)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split("\s+");
            if (!p[0].equals("minor_line")) continue;
            n++;
            String compat = kfc.udp.core.PublicRoomIds.compatVersion(p[1]), tag = kfc.udp.core.PublicRoomIds.versionTag(p[1]);
            if (!compat.equals(p[2]) || !tag.equals(p[3])) {
                bad++;
                System.out.println("어긋남: " + p[1] + " 기준 " + compat + "(기대 " + p[2] + ") 태그 " + tag + "(기대 " + p[3] + ")");
            }
        }
        System.out.println("minor_line 사례 " + n + "개, 어긋남 " + bad + "개");
        if (n == 0) bad++;
        System.exit(bad == 0 ? 0 : 1);
    }
}
