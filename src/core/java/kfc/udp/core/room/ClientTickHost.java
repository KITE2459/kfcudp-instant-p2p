package kfc.udp.core.room;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 클라이언트 틱 따라가기의 방장(서버) 쪽 — LAN 방과 전용 서버(Fabric·NeoForge·Paper)가 같이 쓴다. 켜고 끌 때와 접속자가 들어올 때만
 * 알리고(주기 신호 없음), 접속자가 잰 실제 틱(보고가 없으면 20) 중 바뀐 것만 점수판에 쓴다. 서버 스레드에서만 부른다.
 */
public final class ClientTickHost {
    public interface Out {
        void send(UUID player, boolean follow);

        void score(String player, int tps);
    }

    private boolean follow;
    private final Map<UUID, Integer> reported = new HashMap<>();
    private final Map<UUID, Integer> written = new HashMap<>();

    public boolean following() {
        return follow;
    }

    /** @param online 접속자 UUID -> 이름. 바뀌었으면 true */
    public boolean set(boolean on, Map<UUID, String> online, Out out) {
        if (follow == on) return false;
        follow = on;
        reported.clear();
        written.clear();
        sync(online, out);
        return true;
    }

    /** 서버에 새로 들어온 접속자 — 켜져 있으면 그 사람에게만 알린다(들어올 때 클라이언트가 20 으로 시작하므로). */
    public void joined(UUID player, Out out) {
        if (follow) out.send(player, true);
    }

    /** 접속자의 보고는 믿지 않는 값이다 — 범위만 자르고, 바뀌었으면 바로 점수판에 쓴다. */
    public void report(UUID player, String name, int tps, Out out) {
        if (!follow) return;
        int value = Math.max(0, Math.min(ClientTickRate.LIMIT, tps));
        reported.put(player, value);
        if (!Integer.valueOf(value).equals(written.put(player, value))) out.score(name, value);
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

    private void sync(Map<UUID, String> online, Out out) {
        online.forEach((id, name) -> {
            out.send(id, follow);
            int value = reported.getOrDefault(id, ClientTickRate.VANILLA);
            if (!Integer.valueOf(value).equals(written.put(id, value))) out.score(name, value);
        });
    }
}
