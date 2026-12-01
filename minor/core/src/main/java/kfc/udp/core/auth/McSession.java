package kfc.udp.core.auth;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

/**
 * 인증에 내세우는 마인크래프트 계정 — 클라이언트 모드는 플레이어의 게임 세션, 서버 어댑터는 운영자가 로그인해 보관한 세션이다.
 * 계정이 없으면 uuid()/accessToken() 은 null(그러면 서버의 오프라인 예외 목록만 통과할 수 있다).
 */
public interface McSession {

    UUID uuid();

    String accessToken();

    String name();

    /** 모장 세션 서버에 "이 계정이 이 serverId 에 접속한다"를 등록한다. 게임 라이브러리가 있으면 그걸 쓰고, 없으면 HTTPS 로 직접 한다. */
    default void joinServer(UUID id, String accessToken, String serverId) throws Exception {
        String body = "{\"accessToken\":\"" + accessToken + "\",\"selectedProfile\":\"" + id.toString().replace("-", "")
                + "\",\"serverId\":\"" + serverId + "\"}";
        HttpResponse<String> res = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(
                HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/join"))
                        .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 204 && res.statusCode() != 200) throw new java.io.IOException("joinServer HTTP " + res.statusCode());
    }
}
