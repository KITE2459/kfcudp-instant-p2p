package kfc.udp.client.room;

import kfc.udp.core.room.SessionRoster;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** 최근 플레이어 명단(core 의 {@link SessionRoster})을 1초마다 갱신하는 게임 틱 연결. */
public final class SessionRosterEvents {

    private static int cooldown;

    private SessionRosterEvents() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (--cooldown > 0) return;
            cooldown = SessionRoster.INTERVAL_TICKS;
            SessionRoster.update();
        });
        Runtime.getRuntime().addShutdownHook(new Thread(SessionRoster::flush, "instant-p2p-roster-save"));
    }
}
