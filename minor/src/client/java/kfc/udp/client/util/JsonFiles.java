package kfc.udp.client.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * 밴·화이트리스트·추방 기록 같은 작은 JSON 배열 파일의 읽기/쓰기.
 * <ul>
 *   <li>쓰기는 임시 파일에 쓴 뒤 바꿔치기(move)한다 — 쓰는 도중 게임이 꺼져도 파일이 반쯤 잘리지 않는다(예전엔 그대로 덮어써서 밴 목록을 통째로 잃을 수 있었다).</li>
 *   <li>읽다가 깨진 파일이면 <b>옆으로 치워 두고</b>({@code .corrupt}) 새로 시작한다 — 안 그러면 다음 저장이 깨진 파일을 덮어써 남은 내용까지 잃는다.</li>
 * </ul>
 */
public final class JsonFiles {
    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p");

    private JsonFiles() {}

    /** 파일이 없으면 null, 깨졌으면 {@code .corrupt} 로 치우고 null. */
    public static JsonArray readArray(Path path) {
        if (!Files.exists(path)) return null;
        try {
            return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonArray();
        } catch (Exception e) {
            LOG.warn("[instant-p2p] {} is unreadable ({}); moved aside as .corrupt", path.getFileName(), e.getMessage());
            try { Files.move(path, path.resolveSibling(path.getFileName() + ".corrupt"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
            return null;
        }
    }

    /** 짧은 글(숫자 하나 등)을 통째로 안전하게 쓴다. */
    public static void writeText(Path path, String text) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("[instant-p2p] save failed for {}: {}", path.getFileName(), e.getMessage());
        }
    }

    public static void writeAtomic(Path path, JsonArray arr) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(arr), StandardCharsets.UTF_8);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("[instant-p2p] save failed for {}: {}", path.getFileName(), e.getMessage());
        }
    }
}
