package kfc.udp.paper;

import kfc.udp.core.room.ClientTickHost;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 클라이언트 틱 따라가기의 Paper 쪽 — 접속자의 모드와 플러그인 메시지로 말한다(모양은 Fabric 쪽 server.ClientTickServer 와 같다: 켜짐 = boolean
 * 1바이트, 보고 = varint). 명령 {@code /p2p clienttick follow|vanilla}(콘솔·op), 실제 틱은 점수판 {@code p2p.ctick}. 판단은 core(ClientTickHost).
 */
final class ClientTick implements Listener {
    private static final String STATE = "instant-p2p:client_tick";
    private static final String REPORT = "instant-p2p:client_tick_report";
    private static final String OBJECTIVE = "p2p.ctick";

    private final JavaPlugin plugin;
    private final ClientTickHost host = new ClientTickHost();
    private final ClientTickHost.Out out = new ClientTickHost.Out() {
        @Override public void send(UUID id, boolean follow) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendPluginMessage(plugin, STATE, new byte[]{(byte) (follow ? 1 : 0)}); // 모드가 없으면(채널을 안 듣는 접속자) Bukkit 이 버린다
        }

        @Override public void score(String name, int tps) {
            objective().getScore(name).setScore(tps);
        }
    };

    ClientTick(JavaPlugin plugin) {
        this.plugin = plugin;
        var messenger = plugin.getServer().getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, STATE);
        messenger.registerIncomingPluginChannel(plugin, REPORT, (channel, player, message) -> {
            if (message.length == 1 && message[0] >= 0) host.report(player.getUniqueId(), message[0]); // 100 이하라 varint 는 1바이트
        });
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> host.tick(System.currentTimeMillis(), ClientTick::online, out), 1, 1);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        host.left(e.getPlayer().getUniqueId());
    }

    /** {@code p2p clienttick …} 의 나머지 낱말을 받는다. */
    void command(CommandSender sender, String[] args) {
        String mode = args.length > 1 ? args[1] : "";
        if (!mode.equals("follow") && !mode.equals("vanilla")) {
            sender.sendMessage("Usage: /p2p clienttick follow|vanilla");
            return;
        }
        boolean on = mode.equals("follow");
        if (on) objective();
        host.set(on, online(), System.currentTimeMillis(), out);
        sender.sendMessage(on ? "Client tick now follows the server tick rate." : "Client tick is vanilla again.");
    }

    private static Objective objective() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective o = board.getObjective(OBJECTIVE);
        return o != null ? o : board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, net.kyori.adventure.text.Component.text(OBJECTIVE));
    }

    private static Map<UUID, String> online() {
        Map<UUID, String> out = new LinkedHashMap<>();
        for (Player p : Bukkit.getOnlinePlayers()) out.put(p.getUniqueId(), p.getName());
        return out;
    }
}
