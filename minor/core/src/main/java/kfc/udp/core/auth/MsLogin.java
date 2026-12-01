package kfc.udp.core.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 마이크로소프트 정품 로그인(디바이스 코드 흐름) — 화면이 없는 서버에서 운영자가 다른 기기의 브라우저로 로그인한다.
 * MS 토큰 → Xbox Live → XSTS → 마인크래프트 토큰 → 프로필. 호출하는 쪽({@link ServerAccount})이 갱신 토큰을 보관한다.
 * 등록된 Azure 앱의 client ID 가 필요하다(설정 msClientId).
 */
public final class MsLogin {
    private MsLogin() {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    // 시험용으로 바꿀 수 있다(MsLoginProbe 가 가짜 서버를 띄운다) — 운영에서는 기본값만 쓴다
    private static final String MS = System.getProperty("kfcudp.ms.login", "https://login.microsoftonline.com/consumers/oauth2/v2.0/");
    private static final String XBL = System.getProperty("kfcudp.ms.xbl", "https://user.auth.xboxlive.com/user/authenticate");
    private static final String XSTS = System.getProperty("kfcudp.ms.xsts", "https://xsts.auth.xboxlive.com/xsts/authorize");
    private static final String MC = System.getProperty("kfcudp.ms.mc", "https://api.minecraftservices.com");
    private static final String SCOPE = "XboxLive.signin offline_access";

    /** 사용자에게 보여줄 안내와 폴링에 쓰는 값. */
    public record Device(String deviceCode, String userCode, String verificationUri, int intervalSec, int expiresInSec) {}

    /** 마인크래프트 쪽 결과. */
    public record Minecraft(String accessToken, long expiresAtMs, String uuid, String name) {}

    /** 로그인이 안 되는 이유(사용자에게 그대로 보여줄 문구). */
    public static final class LoginException extends IOException {
        public LoginException(String m) { super(m); }
    }

    public static Device begin(String clientId) throws IOException, InterruptedException {
        JsonObject o = postForm(MS + "devicecode", "client_id=" + enc(clientId) + "&scope=" + enc(SCOPE));
        if (!o.has("device_code")) throw new LoginException("디바이스 코드를 못 받았다: " + err(o));
        return new Device(o.get("device_code").getAsString(), o.get("user_code").getAsString(), o.get("verification_uri").getAsString(),
                o.has("interval") ? o.get("interval").getAsInt() : 5, o.has("expires_in") ? o.get("expires_in").getAsInt() : 900);
    }

    /** 사용자가 로그인할 때까지 기다린다(블로킹). 돌려주는 JSON 에 access_token·refresh_token 이 있다. */
    public static JsonObject awaitToken(String clientId, Device d) throws IOException, InterruptedException {
        long end = System.currentTimeMillis() + d.expiresInSec() * 1000L;
        int interval = Math.max(2, d.intervalSec());
        while (System.currentTimeMillis() < end) {
            Thread.sleep(interval * 1000L);
            JsonObject o = postForm(MS + "token", "grant_type=" + enc("urn:ietf:params:oauth:grant-type:device_code")
                    + "&client_id=" + enc(clientId) + "&device_code=" + enc(d.deviceCode()));
            if (o.has("access_token")) return o;
            String e = o.has("error") ? o.get("error").getAsString() : "";
            if (e.equals("authorization_pending")) continue;
            if (e.equals("slow_down")) { interval += 5; continue; }
            throw new LoginException("로그인이 끝나지 않았다: " + err(o));
        }
        throw new LoginException("제한 시간이 지났다 — 다시 시도하라");
    }

    public static JsonObject refresh(String clientId, String refreshToken) throws IOException, InterruptedException {
        JsonObject o = postForm(MS + "token", "grant_type=refresh_token&client_id=" + enc(clientId)
                + "&refresh_token=" + enc(refreshToken) + "&scope=" + enc(SCOPE));
        if (!o.has("access_token")) throw new LoginException("로그인 갱신 실패(다시 로그인해야 한다): " + err(o));
        return o;
    }

    /** MS 액세스 토큰 → 마인크래프트 토큰과 프로필. */
    public static Minecraft toMinecraft(String msAccessToken) throws IOException, InterruptedException {
        JsonObject xbl = postJson(XBL,
                "{\"Properties\":{\"AuthMethod\":\"RPS\",\"SiteName\":\"user.auth.xboxlive.com\",\"RpsTicket\":\"d=" + msAccessToken
                        + "\"},\"RelyingParty\":\"http://auth.xboxlive.com\",\"TokenType\":\"JWT\"}");
        if (!xbl.has("Token")) throw new LoginException("Xbox Live 인증 실패");
        JsonObject xsts = postJson(XSTS,
                "{\"Properties\":{\"SandboxId\":\"RETAIL\",\"UserTokens\":[\"" + xbl.get("Token").getAsString()
                        + "\"]},\"RelyingParty\":\"rp://api.minecraftservices.com/\",\"TokenType\":\"JWT\"}");
        if (!xsts.has("Token")) throw new LoginException("Xbox 인증 실패(XErr " + (xsts.has("XErr") ? xsts.get("XErr").getAsString() : "?")
                + ") — 2148916233 은 Xbox 프로필이 없는 계정, 2148916238 은 미성년 계정(가족 설정 필요)");
        String uhs = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();
        JsonObject mc = postJson(MC + "/authentication/login_with_xbox",
                "{\"identityToken\":\"XBL3.0 x=" + uhs + ";" + xsts.get("Token").getAsString() + "\"}");
        if (!mc.has("access_token")) {
            String why = mc.has("errorMessage") ? mc.get("errorMessage").getAsString() : mc.has("error") ? mc.get("error").getAsString() : "";
            throw new LoginException("마인크래프트 로그인 실패" + (why.isEmpty() ? "" : ": " + why)
                    + (why.contains("app registration") ? " — 이 Azure 앱은 아직 Mojang 의 마인크래프트 API 승인을 받지 않았다(aka.ms/AppRegInfo)" : ""));
        }
        String token = mc.get("access_token").getAsString();
        long exp = System.currentTimeMillis() + (mc.has("expires_in") ? mc.get("expires_in").getAsLong() : 3600) * 1000L;
        HttpResponse<String> res = HTTP.send(HttpRequest.newBuilder(URI.create(MC + "/minecraft/profile"))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 404) throw new LoginException("이 계정은 마인크래프트 자바 에디션을 가지고 있지 않다");
        JsonObject p = parse(res);
        if (!p.has("id")) throw new LoginException("프로필을 못 받았다: HTTP " + res.statusCode());
        return new Minecraft(token, exp, p.get("id").getAsString(), p.get("name").getAsString());
    }

    private static String err(JsonObject o) {
        return o.has("error_description") ? o.get("error_description").getAsString().split("\r?\n")[0]
                : o.has("error") ? o.get("error").getAsString() : "알 수 없는 오류";
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static JsonObject postForm(String url, String body) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    private static JsonObject postJson(String url, String body) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    private static JsonObject send(HttpRequest req) throws IOException, InterruptedException {
        return parse(HTTP.send(req, HttpResponse.BodyHandlers.ofString()));
    }

    private static JsonObject parse(HttpResponse<String> res) throws IOException {
        try {
            return JsonParser.parseString(res.body()).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new LoginException("예상 밖 응답(HTTP " + res.statusCode() + ")");
        }
    }
}
