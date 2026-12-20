package kfc.udp.core.moderation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.stream.Collectors;

/**
 * 방 공지에 실리는 밴 해시 — 클라이언트 모드(BanList)와 서버 어댑터가 같이 쓴다. 시그널링 서버(hostbans.go)와 같은 식이어야 한다.
 * SHA-256("방코드:UUID") 앞 8바이트를 URL-safe Base64(패딩 없음)로. UUID 는 반드시 <b>하이픈 있는 소문자</b>({@code UUID.toString()}) —
 * 받는 쪽(방 목록)이 자기 UUID 를 그 모양으로 해시하므로 하이픈 없는 값은 영원히 안 맞는다.
 * 이 클래스는 설정 파일을 읽지 않는다(BanList 는 클래스가 로드될 때 클라이언트 밴 파일을 읽으므로 서버 어댑터가 직접 부르면 안 된다).
 */
public final class BanHash {
    private BanHash() {}

    public static String of(String roomCode, String uuid) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest((roomCode + ":" + uuid).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(d, 8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // SHA-256은 모든 JVM에 필수로 들어 있다
        }
    }

    public static String encode(String roomCode, Collection<String> uuids) {
        return uuids.stream().map(u -> of(roomCode, u)).collect(Collectors.joining(","));
    }
}
