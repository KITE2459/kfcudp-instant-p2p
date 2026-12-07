package kfc.udp.core.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.Map;

/**
 * 프록시(Velocity)가 백엔드 서버들이 보고한 접속자 수를 모으는 곳 — 프록시 하나가 보는 사람은 자기 프록시로 들어온 사람뿐인데, 같은 백엔드에 다른 프록시
 * (도메인용 등)로 들어온 사람도 있을 수 있어서 인게임 실제 인원은 백엔드가 안다. 백엔드마다 가장 최근 보고 하나만 쓰고, {@link #FRESH_MS} 넘게 소식이 없으면
 * 버린다(보고를 못 보내는 백엔드는 프록시가 아는 인원으로 센다). 백엔드가 보낸 값이지만 범위(0~1000)는 자른다.
 */
public final class ProxyCounts {

    static final long FRESH_MS = 90_000;

    private record Report(int n, long at) {}

    private final Map<String, Report> byServer = new HashMap<>();

    /** 백엔드 서버 {@code server} 의 보고 한 건(JSON)을 받는다. 보고가 아니거나 깨졌으면 false. */
    public synchronized boolean accept(String server, String json, long now) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (!o.has("k") || !"count".equals(o.get("k").getAsString()) || !o.has("n")) return false;
            int n = Math.max(0, Math.min(1000, o.get("n").getAsInt()));
            byServer.put(server, new Report(n, now));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@code server} 의 최근 보고(없거나 낡았으면 0). */
    public synchronized int reported(String server, long now) {
        Report r = byServer.get(server);
        return r != null && now - r.at() <= FRESH_MS ? r.n() : 0;
    }

    /** 프록시가 아는 인원({@code known})과 백엔드 보고 중 큰 쪽 — 보고가 한 박자 늦어도 프록시가 아는 사람보다 줄지 않는다. */
    public synchronized int count(String server, int known, long now) {
        return Math.max(known, reported(server, now));
    }

    public synchronized void clear() {
        byServer.clear();
    }

    /** 백엔드 서버의 보고 메시지. */
    public static String message(int n) {
        return "{\"k\":\"count\",\"n\":" + Math.max(0, n) + "}";
    }
}
