package kfc.udp.core.room;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientTickHostTest {
    @Test void sendsOnEventsAndScoresOnlyChanges() {
        UUID a = new UUID(0, 1);
        Map<UUID, String> online = Map.of(a, "a");
        List<String> log = new ArrayList<>();
        ClientTickHost.Out out = new ClientTickHost.Out() {
            @Override public void send(UUID id, boolean follow) { log.add("send " + follow); }
            @Override public void score(String name, int tps) { log.add(name + "=" + tps); }
        };
        ClientTickHost host = new ClientTickHost();
        host.joined(a, out); // 꺼져 있으면 아무 일 없다
        host.report(a, "a", 60, out);
        host.set(true, online, out);
        host.report(a, "a", 999, out);
        host.report(a, "a", 999, out); // 같은 값은 다시 쓰지 않는다
        host.joined(a, out);
        host.set(false, online, out);
        assertEquals(List.of("send true", "a=20", "a=100", "send true", "send false", "a=20"), log);
    }
}
