package kfc.udp.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * 공개 방 목록 로비의 이름 규칙 — 채널(대소문자 무시)과 모드 버전을 해시로만 넣어서 서버 로그·URL 에 원문이 남지 않게 하고,
 * <b>모드 버전이 다른 방은 서로 안 보이게</b> 로비를 버전별로 나눈다. 호스트(공지)와 방 목록(조회)이 같은 규칙을 써야 하므로 한곳에 둔다.
 */
public final class PublicRoomIds {

    private static final String PREFIX = "__instant_p2p_public_rooms__";
    /** 로비를 쪼개는 샤드 수 — 방 코드의 해시로 정해진다. */
    public static final int SHARD_COUNT = 4;

    private PublicRoomIds() {}

    public static int shardFor(String roomCode) {
        return Math.floorMod(roomCode.hashCode(), SHARD_COUNT);
    }

    /** 채널 하나의 shard(0..SHARD_COUNT-1)번 공개 방 목록 로비의 실제 경로. */
    public static String lobbyId(String channel, int shard, String modVersion) {
        return PREFIX + "_" + sha256Prefix8(channel.toLowerCase(Locale.ROOT)) + "_" + versionTag(modVersion) + "_" + shard;
    }

    /** 모드 버전의 SHA-256 앞 8바이트 — 방 목록 질문에 실리는 값(마인크래프트 버전은 일부러 안 섞는다). */
    public static String versionTag(String modVersion) {
        return sha256Prefix8(compatVersion(modVersion));
    }

    /**
     * 공방이 서로 보이는 기준 — 앞 두 자리만("1.8.1" → "1.8"). 버전은 릴리스.메인.마이너(1.8부터): 셋째 자리(화면 수정·버그 핫픽스)는 호환이 같고,
     * 둘째 자리가 올라가면 갈라진다.
     */
    public static String compatVersion(String v) {
        String[] p = v.split("\\.");
        return p.length <= 2 ? v : String.join(".", java.util.Arrays.copyOf(p, 2));
    }

    private static String sha256Prefix8(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
