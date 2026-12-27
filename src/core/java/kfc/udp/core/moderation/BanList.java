package kfc.udp.core.moderation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import kfc.udp.core.util.JsonFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 밴·차단 데이터 — 파일 저장, 방 목록 차단 해시, 터널 포트→IP 대응, 로그인 도배 막기, 방 정원.
 * 마인크래프트를 모르는 부분만 모았다. 명령어·로그인 거부·킥처럼 서버 객체를 만지는 쪽은 클라이언트의 {@code P2PBanManager}.
 * (원래 P2PBanManager 의 위쪽 절반이다 — 클래스 주석은 그쪽에 있다.)
 */
public final class BanList {

    private BanList() {}

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-ban");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ISO_INSTANT;

    private static final Path CONFIG_DIR     = Path.of("config", "instant-p2p");
    private static final Path BANNED_PLAYERS = CONFIG_DIR.resolve("banned-players.json");
    private static final Path BANNED_IPS     = CONFIG_DIR.resolve("banned-ips.json");

    private static final Map<String, JsonObject> bannedPlayers = new LinkedHashMap<>();
    private static final Map<String, JsonObject> bannedIps     = new LinkedHashMap<>(); // 예전 방식: IP 로 건 밴
    private static final Map<String, JsonObject> ipBannedPlayers = new LinkedHashMap<>(); // UUID → IP 밴(IP 는 서버가 안다)

    /**
     * 터널을 지나면 모든 조인자가 127.0.0.1 로 보이기 때문에
     * MC 가 보는 로컬 포트 → 실제 원격 IP 매핑을 QuicHost 가 등록해 준다.
     */
    public static final Map<Integer, String> tunnelPortToIp = new ConcurrentHashMap<>();
    // 직결/중계 표시는 IP 가 아니라 <b>터널 포트</b>로 찾는다 — 중계 접속자는 전원이 우리 TURN 서버 주소로 보여서 IP 로는 구분이 안 되고(IP 밴 매핑도 일부러 안 한다),
    // 그러면 중계 접속자의 참여 메시지에 (중계 통신)이 안 붙었다. 값은 연결의 현재 상태를 읽는 함수라 2초 뒤 정정도 따라온다.
    public static final Map<Integer, java.util.function.Supplier<Boolean>> tunnelPortType = new ConcurrentHashMap<>();
    public static final Map<UUID, java.util.function.Supplier<Boolean>>     uuidToType     = new ConcurrentHashMap<>();

    // 재입장 도배 막기 — 나갔다 들어오기를 반복하면 "들어왔습니다/나갔습니다" 메시지가 모두에게 쌓이고 방장의 로그인 처리가 계속 돈다.
    // 누구에게나 같은 기준: 한 계정이 60초에 6번 넘게 로그인을 시도하면 2분 동안 로그인을 거절한다(거절된 시도도 센다 — 계속 두드리면 계속 막힌다).
    private static final Map<UUID, java.util.ArrayDeque<Long>> loginTimes = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> loginLockUntil = new ConcurrentHashMap<>();

    public static boolean loginTooOften(UUID id) {
        long now = System.currentTimeMillis();
        Long lock = loginLockUntil.get(id);
        if (lock != null && now < lock) return true;
        if (loginTimes.size() > 512) { // 오래된 항목 정리 — 계정을 바꿔 가며 맵을 불리지 못하게 상한을 둔다
            loginTimes.clear();
            loginLockUntil.entrySet().removeIf(e -> now >= e.getValue());
        }
        java.util.ArrayDeque<Long> q = loginTimes.computeIfAbsent(id, k -> new java.util.ArrayDeque<>());
        synchronized (q) {
            q.addLast(now);
            while (!q.isEmpty() && now - q.peekFirst() > 60_000) q.pollFirst();
            if (q.size() > 6) {
                loginLockUntil.put(id, now + 120_000);
                q.clear();
                return true;
            }
        }
        return false;
    }

    /** 방 정원 게이트. KfcudpClient 가 방을 열 때 세팅, 닫을 때 0. */
    public static volatile int roomMaxPlayers = 0;

    /** 밴된 플레이어 이름 */
    public static synchronized List<String> bannedNames() {
        List<String> names = new ArrayList<>();
        for (JsonObject o : bannedPlayers.values()) {
            if (o.has("name")) names.add(o.get("name").getAsString());
        }
        return names;
    }

    /** IP 밴 — 이름(지금 방식)과, 예전에 IP 로 걸어 둔 항목의 표식. 실제 IP 는 띄우지 않는다. */
    public static synchronized List<String> bannedIpList() {
        List<String> out = new ArrayList<>();
        for (JsonObject o : ipBannedPlayers.values()) out.add(o.get("name").getAsString());
        for (String ip : bannedIps.keySet()) out.add(ipTag(ip));
        return out;
    }

    /** 밴된 IP 의 짧은 표식(SHA-256 앞 4바이트 hex) — {@code /pardon-ip} 이 이 표식이나 실제 IP 를 받는다. */
    public static String ipTag(String ip) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(ip.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(d, 0, 4);
        } catch (java.security.NoSuchAlgorithmException e) {
            return "?";
        }
    }

    public static synchronized String resolveBannedIp(String arg) {
        if (bannedIps.containsKey(arg)) return arg;
        for (String ip : bannedIps.keySet()) {
            if (ipTag(ip).equalsIgnoreCase(arg)) return ip;
        }
        return arg;
    }


    // -------------------------------------------------------------------------
    // 데이터 로드 / 저장
    // -------------------------------------------------------------------------

    // 두 밴 맵은 서버 스레드(명령어·로그인 거부), 렌더 스레드(방 목록 필터·차단 아이콘),
    // 공개 방 공지 스레드가 동시에 읽고 쓴다 — 전부 P2PBanManager.class 락 아래서만
    // 만진다(락 없는 LinkedHashMap은 순회 중 수정되면 예외가 나거나 조용히 깨진다).
    public static synchronized void load() {
        bannedPlayers.clear();
        bannedIps.clear();
        loadMap(BANNED_PLAYERS, bannedPlayers, "uuid");
        ipBannedPlayers.clear();
        loadMap(BANNED_IPS,     bannedIps,     "ip");
        loadMap(BANNED_IPS,     ipBannedPlayers, "uuid");
        banListVersion++;
    }

    /** 밴 목록이 바뀔 때마다 오른다 — RoomListScreen이 바뀌었을 때만 방 목록을 다시 거르는 데 쓴다. */
    private static volatile int banListVersion = 0;

    public static int banListVersion() {
        return banListVersion;
    }

    private static void loadMap(Path path, Map<String, JsonObject> map, String key) {
        JsonArray arr = JsonFiles.readArray(path); // 깨진 파일은 치워 두고 새로 시작 — 첫 저장이 덮어써 남은 밴까지 잃지 않게
        if (arr == null) return;
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                if (o.has(key)) map.put(o.get(key).getAsString(), o);
            } catch (Exception ex) { // 항목 하나가 이상해도 나머지 밴을 버리지 않는다
                LOG.warn("[instant-p2p] skipped a bad entry in {}", path.getFileName());
            }
        }
    }

    private static void save(Path path, Map<String, JsonObject> map) {
        JsonArray arr = new JsonArray();
        map.values().forEach(arr::add);
        JsonFiles.writeAtomic(path, arr);
    }

    // -------------------------------------------------------------------------
    // 밴 데이터 조작
    // -------------------------------------------------------------------------

    public static void banPlayer(String uuid, String name, String reason) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        o.addProperty("created", FMT.format(Instant.now()));
        o.addProperty("source", "instant-p2p");
        o.addProperty("expires", "forever");
        o.addProperty("reason", reason != null ? reason : "Banned by operator.");
        synchronized (BanList.class) {
            bannedPlayers.put(uuid, o);
            banListVersion++;
            save(BANNED_PLAYERS, bannedPlayers);
        }
        kfc.udp.core.HostBridge.aclChanged(); // 서버가 협상 전에 막는다 — 안 보내면 방을 다시 열 때까지 밴한 상대가 방장 주소를 받는다
        // 내가 지금 공개 방을 열고 있으면 새 밴 목록을 즉시 재공지 — 그래야 밴한
        // 상대에게 내 방이 곧장 안 보인다(재접속/코드 재생성을 기다리지 않고).
        kfc.udp.core.HostBridge.republishPublicRoomIfActive();
        kfc.udp.core.Core.env().hideChat(uuid, true); // 바닐라 "채팅에서 숨기기"도 같이
    }

    /**
     * IP 밴은 <b>계정(UUID·이름)만</b> 적는다 — 방장은 상대 IP 를 받지도 저장하지도 않는다. 그 계정이 접속했던 IP 는 시그널링 서버가
     * 해시로 기억해 막는다(acl 의 ipBanned, 서버 hostipban.go).
     */
    public static void banIpPlayer(String uuid, String name, String reason) {
        JsonObject o = new JsonObject();
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        o.addProperty("created", FMT.format(Instant.now()));
        o.addProperty("source", "instant-p2p");
        o.addProperty("expires", "forever");
        o.addProperty("reason", reason != null ? reason : "Banned by operator.");
        synchronized (BanList.class) {
            ipBannedPlayers.put(uuid, o);
            saveIps();
        }
        kfc.udp.core.HostBridge.aclChanged();
        kfc.udp.core.HostBridge.republishPublicRoomIfActive();
        kfc.udp.core.Core.env().hideChat(uuid, true);
    }

    public static synchronized boolean isIpBannedPlayer(String uuid) {
        return ipBannedPlayers.containsKey(uuid);
    }

    public static synchronized String getIpBanPlayerReason(String uuid) {
        return reasonOf(ipBannedPlayers.get(uuid));
    }

    public static boolean pardonIpPlayer(String name) {
        List<String> removed = new ArrayList<>();
        synchronized (BanList.class) {
            ipBannedPlayers.entrySet().removeIf(e -> {
                boolean match = e.getValue().get("name").getAsString().equalsIgnoreCase(name);
                if (match) removed.add(e.getKey());
                return match;
            });
            if (!removed.isEmpty()) saveIps();
        }
        if (removed.isEmpty()) return false;
        kfc.udp.core.HostBridge.aclChanged();
        kfc.udp.core.HostBridge.republishPublicRoomIfActive();
        removed.forEach(uuid -> kfc.udp.core.Core.env().hideChat(uuid, false));
        return true;
    }

    private static void saveIps() {
        JsonArray arr = new JsonArray();
        bannedIps.values().forEach(arr::add);       // 예전 방식(IP) — 새로 만들지 않고 해제만 된다
        ipBannedPlayers.values().forEach(arr::add);
        JsonFiles.writeAtomic(BANNED_IPS, arr);
    }

    public static void pardonPlayer(String name) {
        List<String> removedUuids = new ArrayList<>();
        synchronized (BanList.class) {
            // 파일을 손으로 고쳐 name이 빠진 항목이 있어도 명령어가 NPE로 죽지 않게.
            bannedPlayers.entrySet().removeIf(e -> {
                JsonElement n = e.getValue().get("name");
                boolean match = n != null && n.getAsString().equalsIgnoreCase(name);
                if (match) removedUuids.add(e.getKey());
                return match;
            });
            if (!removedUuids.isEmpty()) {
                banListVersion++;
                save(BANNED_PLAYERS, bannedPlayers);
            }
        }
        if (removedUuids.isEmpty()) return;
        kfc.udp.core.HostBridge.aclChanged();
        kfc.udp.core.HostBridge.republishPublicRoomIfActive();
        removedUuids.forEach(uuid -> kfc.udp.core.Core.env().hideChat(uuid, false)); // 바닐라 숨기기도 같이 해제
    }

    /** {@link #pardonPlayer}는 이름으로 찾지만(사람이 명령어로 칠 때 편함), 방
     * 목록 화면(RoomListScreen)의 차단 해제 클릭은 이미 UUID를 들고 있으므로
     * 이름 매칭 없이 정확히 그 항목만 지운다. */
    /** 서버에 알릴 접근 제어(방장의 밴·허용 목록, 디스코드 인증자만 입장) — 서버가 접속 협상 전에 적용한다(서버 roomacl.go). */
    public static String aclJson() {
        JsonObject o = new JsonObject();
        JsonArray banned = new JsonArray();
        JsonArray ipBanned = new JsonArray();
        synchronized (BanList.class) {
            for (String u : bannedPlayers.keySet()) banned.add(u.replace("-", ""));
            for (String u : ipBannedPlayers.keySet()) {
                banned.add(u.replace("-", "")); // ipBanned 를 모르는 서버에서도 그 계정은 막힌다
                ipBanned.add(u.replace("-", ""));
            }
        }
        o.add("ipBanned", ipBanned);
        o.add("banned", banned);
        java.util.List<String> allow = WhiteList.allowListOrNull();
        if (allow == null) {
            o.add("allow", com.google.gson.JsonNull.INSTANCE);
        } else {
            JsonArray a = new JsonArray();
            for (String u : allow) a.add(u.replace("-", ""));
            o.add("allow", a);
        }
        o.addProperty("discordOnly", kfc.udp.core.config.P2PConfig.isDiscordOnly()); // 디스코드 인증자만 입장(서버가 rvJoin 에서 막는다)
        return o.toString();
    }

    public static void pardonPlayerByUuid(String uuid) {
        boolean removed;
        synchronized (BanList.class) {
            removed = bannedPlayers.remove(uuid) != null;
            if (removed) {
                banListVersion++;
                save(BANNED_PLAYERS, bannedPlayers);
            }
        }
        if (!removed) return;
        kfc.udp.core.HostBridge.aclChanged();
        kfc.udp.core.HostBridge.republishPublicRoomIfActive();
        kfc.udp.core.Core.env().hideChat(uuid, false); // 바닐라 숨기기도 같이 해제
    }

    public static synchronized void pardonIp(String ip) {
        bannedIps.remove(ip);
        save(BANNED_IPS, bannedIps);
    }

    public static synchronized boolean isPlayerBanned(String uuid) {
        return bannedPlayers.containsKey(uuid);
    }

    public static synchronized boolean hasBannedPlayers() {
        return !bannedPlayers.isEmpty();
    }
    /** 방 목록의 "차단 목록" 관리 화면(BlockedPlayersScreen)에서 쓴다 — 방
     * 목록 필터에 걸려 안 보이게 된 방장들을 이름으로라도 다시 볼 수 있게, 지금
     * 밴 목록에 있는 전체 UUID+이름. 순서는 삽입 순서 그대로(딱히 의미 없음). */
    public record BannedEntry(String uuid, String name) {}

    public static synchronized List<BannedEntry> listBannedPlayers() {
        List<BannedEntry> list = new ArrayList<>();
        for (JsonObject o : bannedPlayers.values()) {
            list.add(new BannedEntry(o.get("uuid").getAsString(), o.has("name") ? o.get("name").getAsString() : ""));
        }
        return list;
    }

    /** 방 공지 payload에 실어 보낼 밴 목록 — UUID 원문 대신 방 코드로 솔팅한 해시(쉼표로 이어붙임).
     * 원문을 실으면 로비에 붙은 누구나(패킷 캡처만으로도) 방장이 누구를 차단했는지 읽을 수 있었다.
     * 방마다 솔트가 달라 다른 방 목록과 대조해 같은 사람을 추적할 수도 없다. 단, 특정 UUID를 이미
     * 알면 "이 방장이 그 사람을 차단했나"는 확인된다 — 받는 쪽이 스스로 확인하는 구조상 불가피하다. */
    public static synchronized String encodeBannedPlayerHashes(String roomCode) {
        return String.join(",", java.util.stream.Stream.concat(bannedPlayers.keySet().stream(), ipBannedPlayers.keySet().stream())
                .distinct().map(uuid -> banHash(roomCode, uuid)).toList());
    }

    /** 다른 방장의 payload에서 온 해시 목록에 내가 있는지 — "그 방장이 나를 밴했는지" 확인용. */
    public static boolean isBannedIn(String commaSeparatedHashes, String roomCode, String myUuid) {
        if (commaSeparatedHashes == null || commaSeparatedHashes.isEmpty() || myUuid == null) return false;
        String mine = banHash(roomCode, myUuid);
        for (String s : commaSeparatedHashes.split(",")) {
            if (s.equals(mine)) return true;
        }
        return false;
    }

    /** 지금 이 방(호스트 서버)에 접속해 있는 플레이어 — 방장 포함. 입장하려는 사람이 자기가 차단한 유저가
     * 방에 있는지 접속을 시작하기 전에 확인할 수 있게 해시로 보내 준다(RoomMembersProbe, QuicHost.sendMembers). */
    private static final Set<UUID> onlinePlayers = ConcurrentHashMap.newKeySet();

    public static void playerJoined(UUID id) {
        onlinePlayers.add(id);
    }

    public static void playerLeft(UUID id) {
        onlinePlayers.remove(id);
    }

    /** 접속 중인 플레이어를 밴 목록과 같은 방식(방 코드로 솔팅한 해시)으로 이어붙인 것. */
    public static String encodeOnlinePlayerHashes(String roomCode) {
        return String.join(",", onlinePlayers.stream().map(id -> banHash(roomCode, id.toString())).toList());
    }

    /** 방장이 보낸 접속자 해시 중 내가 차단한 플레이어들의 이름(차단할 때 기록한 이름, 차단한 순서) — 없으면 빈 목록.
     * 해시는 방장 쪽에서 이름을 알 수 없으니 이름은 내 차단 목록에서 가져온다. */
    public static synchronized List<String> blockedPlayerNamesIn(String commaSeparatedHashes, String roomCode) {
        List<String> names = new ArrayList<>();
        if (commaSeparatedHashes == null || commaSeparatedHashes.isEmpty()) return names;
        List<String> present = List.of(commaSeparatedHashes.split(","));
        for (Map.Entry<String, JsonObject> e : bannedPlayers.entrySet()) {
            if (!present.contains(banHash(roomCode, e.getKey()))) continue;
            JsonObject o = e.getValue();
            names.add(o.has("name") && !o.get("name").getAsString().isEmpty()
                    ? o.get("name").getAsString() : e.getKey().substring(0, Math.min(8, e.getKey().length())));
        }
        return names;
    }

    // SHA-256 앞 8바이트면 충돌은 사실상 없고, UUID 원문(36자)보다 짧아 공지 URL도 줄어든다.
    private static String banHash(String roomCode, String uuid) {
        return BanHash.of(roomCode, uuid);
    }

    public static synchronized boolean isIpBanned(String ip) {
        return bannedIps.containsKey(ip);
    }

    // reason이 빠진 항목(손으로 고친 파일)이어도 로그인 거부 경로가 NPE로 죽지 않게 기본 사유를 쓴다.
    public static synchronized String getBanReason(String uuid) {
        return reasonOf(bannedPlayers.get(uuid));
    }

    public static synchronized String getIpBanReason(String ip) {
        return reasonOf(bannedIps.get(ip));
    }

    private static String reasonOf(JsonObject o) {
        if (o == null) return null;
        return o.has("reason") ? o.get("reason").getAsString() : "Banned by operator.";
    }

    // -------------------------------------------------------------------------
    // 터널 포트 ↔ 실제 IP 매핑 (QuicHost 가 호출)
    // -------------------------------------------------------------------------

    public static void registerTunnelPort(int localPort, String realIp) {
        if (realIp != null && !realIp.isEmpty()) tunnelPortToIp.put(localPort, realIp);
    }

    public static void unregisterTunnelPort(int localPort) {
        tunnelPortToIp.remove(localPort);
        tunnelPortType.remove(localPort);
    }

    /** 터널 포트에 그 연결이 중계인지 읽는 함수를 달아 둔다(IP 밴 매핑과 별개 — 중계 출처도 등록한다). */
    public static void registerTunnelType(int localPort, java.util.function.Supplier<Boolean> relayed) {
        if (relayed != null) tunnelPortType.put(localPort, relayed);
    }

    /** 터널 뒤의 진짜 IP. 매핑이 없으면 소켓 주소 그대로. */
    public static String resolveRealIp(SocketAddress address) {
        if (!(address instanceof InetSocketAddress isa)) return null;
        String mapped = tunnelPortToIp.get(isa.getPort());
        if (mapped != null) return mapped;
        return isa.getAddress() != null ? isa.getAddress().getHostAddress() : null;
    }

    /** 참여 메시지에 (직결 통신)/(중계 통신) 접미사를 붙일 때 사용. null이면 QUIC 터널이 아니거나 아직 모름. */
    public static Boolean connectionTypeOf(UUID uuid) {
        java.util.function.Supplier<Boolean> type = uuidToType.get(uuid);
        return type != null ? type.get() : null;
    }

    public static void setRoomMaxPlayers(int max) {
        roomMaxPlayers = max;
    }

    /** 0이면 방이 닫혀 있거나 정원 게이트가 없다는 뜻. */
    public static int getRoomMaxPlayers() {
        return roomMaxPlayers;
    }

}
