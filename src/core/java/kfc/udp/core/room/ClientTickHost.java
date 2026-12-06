package kfc.udp.core.room;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 클라이언트 틱 따라가기의 방장(서버) 쪽 — LAN 방과 전용 서버(Fabric·NeoForge·Paper)가 같이 쓴다. 켜져 있는 동안 1초마다 접속자에게
 * 켜짐을 다시 알리고(나중에 들어온 사람을 따로 챙기지 않는다), 접속자가 잰 실제 틱(보고가 없으면 20) 중 바뀐 것만 점수판에 쓴다. 서버 스레드에서만 부른다.
 */
public final class ClientTickHost {
    public interface Out {
        void send(UUID player, boolean follow);

        void score(String player, int tps);
    }

    private boolean follow;
    private long lastSync;
    private final Map<UUID, Integer> reported = new HashMap<>();
    private final Map<UUID, Integer> written = new HashMap<>();

    /** @param online 접속자 UUID -> 이름. 바뀌었으면 true */
    public boolean set(boolean on, Map<UUID, String> online, long now, Out out) {
        if (follow == on) return false;
        follow = on;
        reported.clear();
        written.clear();
        sync(online, now, out);
        return true;
    }

    public void tick(long now, Supplier<Map<UUID, String>> online, Out out) {
        if (follow && now - lastSync >= 1000) sync(online.get(), now, out);
    }

    /** 접속자의 보고는 믿지 않는 값이다 — 범위만 자른다. */
    public void report(UUID player, int tps) {
        if (follow) reported.put(player, Math.max(0, Math.min(ClientTickRate.LIMIT, tps)));
    }

    public void left(UUID player) {
        reported.remove(player);
        written.remove(player);
    }

    public void reset() {
        follow = false;
        reported.clear();
        written.clear();
    }

    private void sync(Map<UUID, String> online, long now, Out out) {
        lastSync = now;
        online.forEach((id, name) -> {
            out.send(id, follow);
            int value = reported.getOrDefault(id, ClientTickRate.VANILLA);
            if (!Integer.valueOf(value).equals(written.put(id, value))) out.score(name, value);
        });
    }
}
