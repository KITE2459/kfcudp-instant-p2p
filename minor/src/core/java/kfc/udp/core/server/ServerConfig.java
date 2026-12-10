package kfc.udp.core.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;

/**
 * 서버 어댑터(Fabric 서버·Velocity·단독 하니스)의 설정 파일 — {@code <설정 폴더>/p2p-server.json}.
 * 없으면 기본값으로 만들어 쓰고, 초대 코드는 처음 한 번 만들어 파일에 저장한다(서버는 재시작해도 같은 코드로 열려야 북마크가 산다).
 * 못 읽는 파일(깨진 JSON)은 고쳐 쓰지 않고 기본값을 쓰며 이유를 {@link #loadError} 로 알린다 — 운영자가 손으로 고친 파일을 덮어쓰지 않으려고.
 */
public final class ServerConfig {

    /** 코드에 쓰는 글자 — 대문자·숫자에서 헷갈리는 것(I, O, 0, 1)을 뺐다(클라이언트의 CODE_CHARS 와 같다). */
    static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public boolean enabled = true;
    /**
     * 프록시와의 관계 — "auto"(어댑터가 프록시 뒤인지 알아본다), "standalone"(이 서버가 터널을 연다), "backend"(Velocity 뒤: 터널·하트비트는 프록시가 하고
     * 이 서버는 방장 기록만 프록시로 보낸다).
     */
    public String role = "auto";
    /** 이 서버의 초대 코드(비면 처음 시작할 때 만들어 저장). 접속자는 이 코드만 알면 된다. */
    public String inviteCode = "";
    /** 방 코드를 지키는 비밀 열쇠(처음 한 번 만들어 저장) — 재시작·재로드 때 같은 코드로 곧바로 다시 붙으려면 같은 열쇠여야 한다(시그널링은 다른 열쇠가 잡은 코드를 한동안 거절한다). 남에게 알리지 않는다. */
    public String hostKey = "";
    /** 이 서버의 고정 식별자(처음 한 번 만들어 저장) — 운영자 로그인 정보의 암호화 키 파일 이름과 AAD 가 된다. 바꾸면 다시 로그인해야 한다. */
    public String serverId = "";
    /** 터널이 이어 줄 마인크래프트 주소 "host:port" — 비면 어댑터가 서버의 포트로 채운다. */
    public String target = "";
    /** 공개 방 목록에 올릴지. */
    public boolean publicRoom = false;
    public String title = "";
    /** 공개 방 채널(태그) — 방 목록 필터와 맞는 사람에게만 보인다. */
    public String channel = "";
    public boolean channelAnd = false;
    /** 방 정원 표시(공개 방 목록) — 0 이면 어댑터가 서버의 정원을 쓴다. */
    public int maxPlayers = 0;
    /** 시험용 — 정품 로그인 없이 서버의 오프라인 예외 목록(offline-hosts.json)에 올라 있는 닉네임을 쓴다. 비우면 정품 계정이어야 한다. */
    /** 방 목록에 알릴 마인크래프트 버전 — 비우면 어댑터가 정한 값(Velocity 는 프록시가 지원하는 가장 새 버전). 같은 버전이 아닌 방은 목록에서 "다른 버전" 으로 보인다. */
    public String mcVersion = "";
    public String offlineName = "";
    /** 운영자 정품 로그인(`p2p login`)에 쓰는 Azure 앱 client ID — 비우면 로그인을 못 한다. */
    public String msClientId = "";
    public String signaling = "wss://kite-private-cloud.kro.kr";
    public String stun = "stun:kite-private-cloud.kro.kr:3490";
    public String turn = "turn:kite-private-cloud.kro.kr:3490";

    /** 마지막으로 읽을 때 문제가 있었으면 그 이유(없으면 null). */
    public transient String loadError;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static ServerConfig load(Path file) {
        ServerConfig c = new ServerConfig();
        try {
            if (Files.exists(file)) {
                String json = Files.readString(file, StandardCharsets.UTF_8);
                ServerConfig read = GSON.fromJson(json, ServerConfig.class);
                if (read != null) c = read;
                // 빠진 키(옛 파일)는 기본값으로 채운다
                JsonObject o = GSON.fromJson(json, JsonObject.class);
                ServerConfig d = new ServerConfig();
                if (o != null && !o.has("signaling")) c.signaling = d.signaling;
                if (o != null && !o.has("stun")) c.stun = d.stun;
                if (o != null && !o.has("turn")) c.turn = d.turn;
            }
        } catch (Exception e) {
            c = new ServerConfig();
            c.loadError = "설정 파일을 읽지 못해 기본값을 쓴다(파일은 그대로 둔다): " + e.getMessage();
            return c.withOverrides();
        }
        boolean dirty = !Files.exists(file);
        if (c.inviteCode == null || c.inviteCode.isBlank()) {
            c.inviteCode = newCode();
            dirty = true;
        }
        if (c.hostKey == null || !c.hostKey.matches("[A-Za-z0-9]{16,64}")) {
            c.hostKey = newKey();
            dirty = true;
        }
        if (c.serverId == null || !c.serverId.matches("[0-9a-f-]{36}")) {
            c.serverId = java.util.UUID.randomUUID().toString();
            dirty = true;
        }
        c.inviteCode = c.inviteCode.trim().toUpperCase(java.util.Locale.ROOT);
        if (dirty) c.save(file);
        return c.withOverrides();
    }

    /** JVM 속성으로 주소를 바꾼다(시험 서버용) — 클라이언트와 같은 이름(-Dkfcudp.signaling 등). */
    private ServerConfig withOverrides() {
        signaling = System.getProperty("kfcudp.signaling", signaling);
        stun = System.getProperty("kfcudp.stun", stun);
        turn = System.getProperty("kfcudp.turn", turn);
        return this;
    }

    public void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException e) {
            loadError = "설정 파일을 저장하지 못했다: " + e.getMessage();
        }
    }

    static String newKey() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return java.util.HexFormat.of().formatHex(b);
    }

    /** 새 초대 코드(10자). */
    public static String newCode() {
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) sb.append(CODE_CHARS.charAt(r.nextInt(CODE_CHARS.length())));
        return sb.toString();
    }

    /** 시그널링 HTTP 주소(wss → https). */
    public String signalingHttp() {
        return signaling.replaceFirst("^wss://", "https://").replaceFirst("^ws://", "http://");
    }
}
