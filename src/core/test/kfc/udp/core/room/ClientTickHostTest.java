package kfc.udp.core.room;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientTickHostTest {
    @Test void sendsEverySecondAndScoresOnlyChanges() {
        UUID a = new UUID(0, 1);
        Map<UUID, String> online = Map.of(a, "a");
        List<String> log = new ArrayList<>();
        ClientTickHost.Out out = new ClientTickHost.Out() {
            @Override public void send(UUID id, boolean follow) { log.add("send " + follow); }
            @Override public void score(String name, int tps) { log.add(name + "=" + tps); }
        };
        ClientTickHost host = new ClientTickHost();
        host.report(a, 60); // 꺼져 있을 때의 보고는 버린다
        host.set(true, online, 0, out);
        host.tick(500, () -> online, out);  // 1초 전
        host.report(a, 999);
        host.tick(1000, () -> online, out);
        host.tick(2000, () -> online, out);
        host.set(false, online, 2500, out);
        host.tick(9000, () -> online, out);
        assertEquals(List.of("send true", "a=20", "send true", "a=100", "send true", "send false", "a=20"), log);
    }
}
