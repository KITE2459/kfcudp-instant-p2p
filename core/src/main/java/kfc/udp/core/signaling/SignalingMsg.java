package kfc.udp.core.signaling;


import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * 시그널링 서버 메시지 빌드/파싱 유틸 — 서버가 VILLASframework signaling 을 고쳐 쓴 것이라 메시지 모양이 그 스키마(원래 이름 VillasMsg)다.
 * {@code field}/{@code object} 는 REST 응답(HTTP JSON)을 읽는 데도 쓰는 가벼운 JSON 필드 추출기다.
 * <p>
 * 서버(cmd/server, pkg/msg.go) 스키마:
 * <pre>
 *   {"control":{"peer_id":N,"peers":[{"name":..,"id":..,"remote":..,..}]}}
 *   {"delta":{"full":bool,"joined":[{"name":..,..}],"left":["name",..]}} ← mc-signaling 전용 확장,
 *       공개 방 목록 lobby에서만 옴(control 대신). full=true면 joined가 "지금 전원"이니 기존 걸
 *       버리고 통째로 갈아끼워야 한다 — PublicRoomBrowser 클래스 주석 참고.
 *   {"description":{"spd":"...","type":"offer|answer"}}   ← 필드명이 "spd" (서버 오타 그대로)
 *   {"candidate":{"spd":"candidate:...","mid":"0"}}
 *   {"servers":[{"url":..,"user":..,"pass":..,"realm":..,"expires":..}]}
 *   {"room_update":{"code":..,"title":..,..}}                            ← mc-signaling 전용 확장
 * </pre>
 * 주의: 서버 수신 한도 4096바이트(maxMessageSize), 접속 직후 클라이언트가
 * signals 메시지({} 가능)를 1회 먼저 보내야 하며, 릴레이 메시지에는 발신자 정보가 없다.
 */
public final class SignalingMsg {  // QUIC 전송도 같은 시그널링을 쓴다 — WebRTC 전용이 아니다

    /** 접속 직후 보내는 signals 초기 메시지 */
    public static String hello() { return "{}"; }

    public static String description(String type, String sdp) {
        return "{\"description\":{\"spd\":\"" + escape(sdp) + "\",\"type\":\"" + type + "\"}}";
    }

    public static String candidate(String candidate, String mid) {
        return "{\"candidate\":{\"spd\":\"" + escape(candidate) + "\",\"mid\":\"" + escape(mid) + "\"}}";
    }

    /** mc-signaling 전용 확장 — 공개 방 정보 하나(PublicRoomAnnouncer 클래스 주석 참고). 서버는
     * 내용을 해석하지 않고 같은 로비의 다른 peer에게 그대로 중계한다. 보낸 peer 이름이 릴레이에
     * 안 실리므로 code를 본문에 직접 담는다. */
    public static String roomUpdate(String code, String title, String nickname, String channel, boolean channelAnd,
                              int currentPlayers, int maxPlayers, String version, String hostUuid,
                              String bannedHashes, long hostRttMs, long openedAtMs, boolean serverMode) {
        return "{\"room_update\":{"
                + "\"code\":\"" + escape(code) + "\","
                + "\"title\":\"" + escape(title) + "\","
                + "\"nickname\":\"" + escape(nickname) + "\","
                + "\"channel\":\"" + escape(channel) + "\","
                + "\"channel_and\":" + channelAnd + ","
                + "\"current\":" + currentPlayers + ","
                + "\"max\":" + maxPlayers + ","
                + "\"version\":\"" + escape(version) + "\","
                + "\"host_uuid\":\"" + escape(hostUuid) + "\","
                + "\"banned_hashes\":\"" + escape(bannedHashes) + "\","
                + "\"host_rtt_ms\":" + hostRttMs + ","
                + "\"opened_at_ms\":" + openedAtMs
                + (serverMode ? ",\"srv\":true" : "")
                + "}}";
    }

    // ── 받은 JSON 읽기 ─────────────────────────────────────────────────────────────
    // 예전에는 글자를 직접 훑어(중괄호를 세고 "키"를 문자열 검색) 읽었다. 그러면 <b>남이 정한 값 안의 글자</b>가 구조로 읽힌다 — 예를 들어 공개 방 로비에 붙은 누구든
    // User-Agent 에 "}}" 를 넣으면 모든 방 목록 시청자의 peer 목록 해석이 틀어져 방들이 사라졌고(서버도 이제 그 값을 보내지 않는다), 값이 역슬래시로 끝나면 다음 필드가
    // 그 값으로 읽혔다. 이제 진짜 JSON 파서로 읽고, 키는 <b>키로 선언된 것만</b> 찾는다(값 안의 글자는 구조가 아니다).

    private static String lastSrc;
    private static JsonElement lastTree;

    /** 같은 메시지를 필드마다 다시 파싱하지 않게 하나만 기억한다. 못 읽으면 null. */
    private static synchronized JsonElement tree(String json) {
        if (json == null) return null;
        if (json.equals(lastSrc)) return lastTree;
        JsonElement t;
        try {
            t = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            t = null;
        }
        lastSrc = json;
        lastTree = t;
        return t;
    }

    /** 문서 순서대로 처음 나오는 이 이름의 <b>멤버 값</b> — 객체·배열 안쪽도 찾지만 문자열 값 안은 보지 않는다. 없으면 null. */
    private static JsonElement find(JsonElement e, String key) {
        if (e == null) return null;
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has(key)) return o.get(key);
            for (var m : o.entrySet()) {
                JsonElement r = find(m.getValue(), key);
                if (r != null) return r;
            }
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                JsonElement r = find(x, key);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** 메시지의 <b>맨 위 키</b>로 이 이름이 있는지 — 메시지 종류를 가릴 때 쓴다. */
    public static boolean has(String json, String key) {
        JsonElement t = tree(json);
        return t != null && t.isJsonObject() && t.getAsJsonObject().has(key);
    }

    /** control.peers 배열 → [name, remote(연결 안 됐으면 null)] 목록 */
    public static List<String[]> peers(String json) {
        return peerObjects(json, "peers");
    }

    /** delta.joined 배열 → [name, remote] 목록 — peers()와 같은 모양(Peer 객체 배열)이라 키만 다르다. */
    static List<String[]> joined(String json) {
        return peerObjects(json, "joined");
    }

    /** delta.left 배열 → 이름 목록(문자열 배열, 객체가 아니다). */
    static List<String> left(String json) {
        List<String> out = new ArrayList<>();
        JsonElement arr = find(tree(json), "left");
        if (arr != null && arr.isJsonArray()) {
            for (JsonElement e : arr.getAsJsonArray()) {
                if (e.isJsonPrimitive()) out.add(e.getAsString());
            }
        }
        return out;
    }

    /** delta.full — true면 joined가 "지금 전원"(기존 걸 버리고 통째로 갈아끼워야 함)이라는 뜻. */
    static boolean isFullDelta(String json) {
        String delta = object(json, "delta");
        return delta != null && "true".equals(field(delta, "full"));
    }

    /** {key: [ {..}, {..} ]} 형태의 오브젝트 배열 → [name, remote] 목록. peers/joined가 공유. */
    private static List<String[]> peerObjects(String json, String key) {
        return objectsOf(json, key, "name", "remote");
    }

    /** servers 배열 → [url, user, pass] 목록 */
    static List<String[]> servers(String json) {
        return objectsOf(json, "servers", "url", "user", "pass");
    }

    /** 배열 멤버 key 의 각 객체에서 fields 를 꺼낸다(없는 값은 null). */
    private static List<String[]> objectsOf(String json, String key, String... fields) {
        List<String[]> out = new ArrayList<>();
        JsonElement arr = find(tree(json), key);
        if (arr == null || !arr.isJsonArray()) return out;
        for (JsonElement e : arr.getAsJsonArray()) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            String[] row = new String[fields.length];
            for (int i = 0; i < fields.length; i++) row[i] = primitive(o.get(fields[i]));
            out.add(row);
        }
        return out;
    }

    /** {"key":{...}} 내부 오브젝트 추출 — 값이 객체가 아니면 null. */
    public static String object(String json, String key) {
        JsonElement e = find(tree(json), key);
        return e != null && e.isJsonObject() ? e.toString() : null;
    }

    /** 문자열/숫자/불리언 필드 추출 — 값이 없거나 null 이거나 객체·배열이면 null. */
    public static String field(String json, String key) {
        return primitive(find(tree(json), key));
    }

    private static String primitive(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r\n", "\\r\\n").replace("\n", "\\n").replace("\r", "\\r");
    }

    private SignalingMsg() {}
}