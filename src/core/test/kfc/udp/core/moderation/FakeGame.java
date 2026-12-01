package kfc.udp.core.moderation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import kfc.udp.core.game.GamePlayer;
import kfc.udp.core.game.ModerationServer;
import kfc.udp.core.game.RoomContext;

/** 게임 없이 돌리는 가짜 서버·플레이어·방 — 호출을 기록한다. */
final class FakeGame implements ModerationServer, RoomContext {

    static final class P implements GamePlayer {
        final UUID id; final String name;
        double x, y, z; float yaw, pitch;
        boolean spectator, hidden, cameraSelf = true;
        int spectateCalls;
        final List<Object> chat = new ArrayList<>();
        final List<String> teleports = new ArrayList<>();

        P(UUID id, String name, double x, double y, double z) { this.id = id; this.name = name; this.x = x; this.y = y; this.z = z; }

        @Override public UUID id() { return id; }
        @Override public String name() { return name; }
        @Override public double x() { return x; }
        @Override public double y() { return y; }
        @Override public double z() { return z; }
        @Override public float yaw() { return yaw; }
        @Override public float pitch() { return pitch; }
        @Override public boolean isSpectator() { return spectator; }
        @Override public boolean setSpectator() { spectateCalls++; boolean changed = !spectator; spectator = true; return changed; }
        @Override public boolean isInvisible() { return hidden; }
        @Override public void setHidden(boolean on) { hidden = on; }
        @Override public boolean cameraIsSelf() { return cameraSelf; }
        @Override public void resetCamera() { cameraSelf = true; }
        @Override public void teleport(double nx, double ny, double nz, float nyaw, float npitch) {
            x = nx; y = ny; z = nz; yaw = nyaw; pitch = npitch;
            teleports.add(String.format("%.1f,%.1f,%.1f", nx, ny, nz));
        }
        @Override public void sendChat(Object message) { chat.add(message); }
    }

    final Map<UUID, P> players = new LinkedHashMap<>();
    final List<String> commands = new ArrayList<>();
    final List<String> kicks = new ArrayList<>();
    final List<String> overlays = new ArrayList<>();
    final List<String> tabRemovals = new ArrayList<>();
    final List<UUID> tabAdds = new ArrayList<>();
    final List<String> holdNotices = new ArrayList<>();
    final List<Runnable> deferred = new ArrayList<>();
    final List<UUID> ops = new ArrayList<>();

    boolean roomActive = true, gate = true;
    UUID host = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    String mode = "survival";

    P add(String name, double x, double y, double z) {
        P p = new P(UUID.nameUUIDFromBytes(name.getBytes()), name, x, y, z);
        players.put(p.id, p);
        return p;
    }

    void runDeferred() {
        List<Runnable> r = new ArrayList<>(deferred);
        deferred.clear();
        r.forEach(Runnable::run);
    }

    // ── ModerationServer ──
    boolean hosting = true;
    final Map<String, Profile> accounts = new LinkedHashMap<>(); // 접속 중이 아닌 계정
    final List<String> literalKicks = new ArrayList<>();
    final List<String> namedKicks = new ArrayList<>();
    final List<String> grants = new ArrayList<>();

    Profile account(String name) {
        Profile p = new Profile(UUID.nameUUIDFromBytes(name.getBytes()), name);
        accounts.put(name.toLowerCase(), p);
        return p;
    }

    @Override public boolean hosting() { return hosting; }
    @Override public boolean isHost(UUID id, String name) { return id.equals(host); }
    @Override public Optional<GamePlayer> playerByName(String name) {
        return players.values().stream().filter(p -> p.name.equalsIgnoreCase(name)).findFirst().map(p -> (GamePlayer) p);
    }
    @Override public Optional<Profile> lookupProfile(String name) {
        Optional<GamePlayer> online = playerByName(name);
        if (online.isPresent()) return Optional.of(new Profile(online.get().id(), online.get().name()));
        return Optional.ofNullable(accounts.get(name.toLowerCase()));
    }
    @Override public void kickLiteral(GamePlayer p, String text) { literalKicks.add(p.name() + ":" + text); }
    @Override public void kickNaming(GamePlayer target, String key, UUID actor) {
        P a = players.get(actor);
        namedKicks.add(target.name() + ":" + key + ":" + (a == null ? "?" : a.name));
    }
    @Override public void grantOp(Profile p, int level) { grants.add("+" + p.name() + ":" + level); if (!ops.contains(p.id())) ops.add(p.id()); }
    @Override public void revokeOp(Profile p) { grants.add("-" + p.name()); ops.remove(p.id()); }

    @Override public Optional<GamePlayer> player(UUID id) { return Optional.ofNullable(players.get(id)); }
    @Override public List<GamePlayer> players() { return new ArrayList<>(players.values()); }
    @Override public void execute(Runnable r) { deferred.add(r); }
    @Override public void runCommand(String c) { commands.add(c); }
    @Override public boolean isOperator(UUID id, String name) { return ops.contains(id); }
    @Override public void removeFromTabList(GamePlayer to, Collection<UUID> ids) { tabRemovals.add(to.name() + "<-" + ids.size()); }
    @Override public void addToTabListForAll(UUID id) { tabAdds.add(id); }
    @Override public void kick(GamePlayer p, String key, String fb, Object... args) { kicks.add(p.name() + ":" + key); }
    @Override public void kickByName(String n, String key, String fb) { kicks.add(n + ":" + key); }
    @Override public void overlay(GamePlayer p, String key, String fb) { overlays.add(p.name() + ":" + key); }
    @Override public void overlayByName(String n, String key, String fb) { overlays.add(n + ":" + key); }
    @Override public void sendHoldNotice(GamePlayer h, Object joinMessage, String name) { holdNotices.add(h.name() + ":" + name); }

    @Override public boolean roomActive() { return roomActive; }
    @Override public boolean approvalGate() { return gate; }
    @Override public UUID hostUuid() { return host; }
    @Override public String activeGameMode() { return mode; }
}
