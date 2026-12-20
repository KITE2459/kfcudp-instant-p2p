package kfc.udp.core.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 서버(Paper·Fabric·NeoForge 전용 서버)의 밴 목록 — 서버가 쓰는 {@code banned-players.json}(바닐라 형식)을 그대로 읽는다.
 * 마인크래프트 버전마다 다른 밴 목록 API 를 어댑터마다 부르지 않으려는 선택이다. 서버는 밴이 바뀔 때 이 파일을 바로 쓴다.
 * 방 공지에 실을 해시를 만들 때 쓰고(ServerCoreEnv), 결과는 방 목록이 밴당한 사람에게 이 방을 숨기는 데 쓰인다.
 */
final class ServerBans {
    private ServerBans() {}

    /** 공지에 실을 수 있는 수 — 시그널링 서버는 공지 해시가 16KB 를 넘으면 통째로 버린다(해시 하나 12자). */
    static final int MAX = 1000;

    private static final DateTimeFormatter EXPIRES = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT);

    /** 하이픈 있는 소문자 UUID 목록(만료된 밴·깨진 줄은 뺀다). 파일이 없거나 못 읽으면 빈 목록. */
    static List<String> uuids(Path file, OffsetDateTime now) {
        List<String> out = new ArrayList<>();
        if (!Files.isRegularFile(file)) return out;
        try (Reader r = Files.newBufferedReader(file)) {
            JsonElement root = JsonParser.parseReader(r);
            if (!root.isJsonArray()) return out;
            JsonArray arr = root.getAsJsonArray();
            for (JsonElement e : arr) {
                if (out.size() >= MAX) break;
                try {
                    JsonObject o = e.getAsJsonObject();
                    if (expired(o, now)) continue;
                    out.add(UUID.fromString(o.get("uuid").getAsString()).toString());
                } catch (RuntimeException ex) {
                    // 줄 하나가 이상해도 나머지 밴은 싣는다
                }
            }
        } catch (Exception e) {
            // 읽는 도중 서버가 파일을 쓰고 있을 수 있다 — 이번엔 빈 목록(다음 공지에 다시 읽는다)
            return new ArrayList<>();
        }
        return out;
    }

    private static boolean expired(JsonObject o, OffsetDateTime now) {
        if (!o.has("expires")) return false;
        String s = o.get("expires").getAsString();
        if (s.isBlank() || s.equalsIgnoreCase("forever")) return false;
        try {
            return OffsetDateTime.parse(s, EXPIRES).isBefore(now);
        } catch (RuntimeException ex) {
            return false; // 모르는 모양이면 밴이 살아 있는 것으로 본다
        }
    }
}
