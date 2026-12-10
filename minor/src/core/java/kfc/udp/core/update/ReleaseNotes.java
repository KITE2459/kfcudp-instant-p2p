package kfc.udp.core.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kfc.udp.core.PublicRoomIds;
import kfc.udp.core.signaling.ModVersionCheck;
import kfc.udp.core.util.L10n;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 게임 안 릴리스 노트 — 원본은 저장소의 assets/instant-p2p/changelog.json 하나다({"versions":[{version, date, ko[], en[]}, …]}, 최신이 먼저).
 * 이 파일은 jar 에 들어가 업데이트 뒤 "달라진 점"에 쓰이고, 릴리스 CI 가 versions 를 그대로 매니페스트의 notes 로 옮겨 업데이트 전 창에도 쓴다.
 * 문구는 다른 사용자 문구처럼 ko·en 둘 다 쓴다. 우리 lang 이 없는 언어는 en 을 본다.
 */
public final class ReleaseNotes {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-update");

    public record Entry(String version, String date, List<String> ko, List<String> en) {
        List<String> lines(boolean korean) {
            return korean && !this.ko.isEmpty() ? this.ko : this.en;
        }
    }

    private ReleaseNotes() {}

    static List<Entry> parse(JsonArray arr) {
        List<Entry> out = new ArrayList<>();
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            JsonElement v = o.get("version");
            if (v == null || !v.isJsonPrimitive()) continue;
            JsonElement d = o.get("date");
            out.add(new Entry(v.getAsString(), d != null && d.isJsonPrimitive() ? d.getAsString() : "", lines(o, "ko"), lines(o, "en")));
        }
        return out;
    }

    private static List<String> lines(JsonObject o, String key) {
        List<String> out = new ArrayList<>();
        if (o.has(key) && o.get(key).isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray(key)) if (e.isJsonPrimitive()) out.add(e.getAsString());
        }
        return out;
    }

    /** jar 에 들어 있는 노트 — 못 읽으면 빈 목록(그러면 "달라진 점"을 띄우지 않는다). */
    public static List<Entry> bundled() {
        try (InputStream in = ReleaseNotes.class.getResourceAsStream("/assets/instant-p2p/changelog.json")) {
            if (in == null) return List.of();
            JsonElement root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            if (root.isJsonObject() && root.getAsJsonObject().has("versions") && root.getAsJsonObject().get("versions").isJsonArray()) {
                return withCompatLine(parse(root.getAsJsonObject().getAsJsonArray("versions")));
            }
        } catch (Exception e) {
            LOG.warn("[update] changelog.json 을 읽지 못했다: {}", e.toString());
        }
        return List.of();
    }

    /**
     * 첫 줄에 "a.b.x간에 공방이 호환됩니다"를 버전에서 만들어 붙인다(1.8 부터) — 노트 원본에는 쓰지 않는다. 서버 매니페스트의 notes 에는 릴리스 때
     * tools/release-notes.jq 가 같은 문장을 붙여 두므로, 여기는 jar 안 노트에만 쓴다.
     */
    static List<Entry> withCompatLine(List<Entry> entries) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            if (ModVersionCheck.compare(e.version(), "1.8") < 0) {
                out.add(e);
                continue;
            }
            String line = PublicRoomIds.compatVersion(e.version()) + ".x";
            List<String> ko = new ArrayList<>(List.of("**" + line + "간에 공방이 호환됩니다.**"));
            ko.addAll(e.ko());
            List<String> en = new ArrayList<>(List.of("**Public rooms are compatible across " + line + ".**"));
            en.addAll(e.en());
            out.add(new Entry(e.version(), e.date(), ko, en));
        }
        return out;
    }

    /**
     * 지난번에 쓴 버전({@code seen}) 뒤에 보여 줄 노트. 처음 깐 사람에게는 없고, 이 기능 전 버전에서 올라온 사람(seen 이 빔)에게는 지금 버전 것 하나만.
     */
    public static List<Entry> whatsNew(List<Entry> all, String seen, String now, boolean existingUser) {
        if (now.equals(seen) || seen.isEmpty() && !existingUser) return List.of();
        List<Entry> entries = between(all, seen.isEmpty() ? "0" : seen, now);
        return seen.isEmpty() && !entries.isEmpty() ? List.of(entries.get(0)) : entries;
    }

    /** from 보다 높고 to 이하인 항목만(놓친 버전 전부), 최신이 먼저. */
    public static List<Entry> between(List<Entry> all, String fromExclusive, String toInclusive) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) {
            if (ModVersionCheck.compare(e.version(), fromExclusive) > 0 && ModVersionCheck.compare(e.version(), toInclusive) <= 0) out.add(e);
        }
        out.sort((a, b) -> ModVersionCheck.compare(b.version(), a.version()));
        return out;
    }

    /** 문서 화면(DocScreen)이 읽는 마크다운 — 버전마다 "## 버전 (날짜)" 장과 "- " 목록. 장은 왼쪽 목차에도 실린다. */
    public static String markdown(List<Entry> entries) {
        boolean korean = "ko".equals(L10n.t("update.notes_lang"));
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            sb.append("## ").append(e.version());
            if (!e.date().isEmpty()) sb.append(" (").append(e.date()).append(")");
            sb.append('\n');
            for (String line : e.lines(korean)) sb.append("- ").append(line).append('\n');
            sb.append('\n');
        }
        return sb.toString();
    }
}
