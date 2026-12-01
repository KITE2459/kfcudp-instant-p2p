package kfc.udp.core.auth;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 서버 운영자의 정품 계정 — 한 번 로그인해 갱신 토큰을 암호화해 둔다({@link TokenStore}: {@code account.dat} + 설정 폴더 밖의 키 파일).
 * 마인크래프트 토큰은 만료 전에 알아서 갱신한다. 토큰 값은 로그·채팅에 찍지 않는다.
 */
public final class ServerAccount implements McSession {

    private static final Gson GSON = new Gson();
    private static final long RENEW_BEFORE_MS = 5 * 60 * 1000L;

    private final TokenStore store;
    private final Supplier<String> clientId;
    private String refreshToken, mcToken, uuid, name;
    private long mcExpiresAt;

    /** @param serverId 이 서버의 고정 식별자(설정의 serverId) — 암호문을 이 서버에 묶는다. */
    public ServerAccount(Path configDir, String serverId, Supplier<String> clientId) {
        this.store = new TokenStore(configDir, serverId);
        this.clientId = clientId;
        load();
    }

    public synchronized boolean loggedIn() { return refreshToken != null && uuid != null; }

    @Override public synchronized UUID uuid() {
        if (uuid == null) return null;
        return UUID.fromString(uuid.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
    }

    @Override public synchronized String name() { return name; }

    /** 마인크래프트 액세스 토큰 — 곧 만료되면 갱신한다. 못 갱신하면 옛 값(만료 전이면)이나 null. */
    @Override public synchronized String accessToken() {
        if (refreshToken == null) return null;
        if (mcToken == null || System.currentTimeMillis() > mcExpiresAt - RENEW_BEFORE_MS) {
            try {
                finish(MsLogin.refresh(clientId.get(), refreshToken));
            } catch (IOException e) {
                return System.currentTimeMillis() < mcExpiresAt ? mcToken : null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return mcToken;
    }

    /** 사용자가 로그인을 마친 뒤의 MS 토큰 응답으로 계정을 채우고 저장한다. */
    public synchronized void completeLogin(JsonObject msToken) throws IOException, InterruptedException {
        finish(msToken);
    }

    private void finish(JsonObject ms) throws IOException, InterruptedException {
        MsLogin.Minecraft mc = MsLogin.toMinecraft(ms.get("access_token").getAsString());
        if (ms.has("refresh_token")) refreshToken = ms.get("refresh_token").getAsString();
        mcToken = mc.accessToken();
        mcExpiresAt = mc.expiresAtMs();
        uuid = mc.uuid();
        name = mc.name();
        save();
    }

    public synchronized void logout() {
        refreshToken = mcToken = uuid = name = null;
        mcExpiresAt = 0;
        store.delete();
    }

    private void load() {
        try {
            JsonObject o = GSON.fromJson(store.load().orElse(null), JsonObject.class);
            if (o == null) return;
            refreshToken = str(o, "refreshToken");
            uuid = str(o, "uuid");
            name = str(o, "name");
        } catch (Exception ignored) { // 깨진 내용 — 로그인 안 한 것으로 본다(다시 로그인하면 덮어쓴다)
        }
    }

    private void save() throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("refreshToken", refreshToken);
        o.addProperty("uuid", uuid);
        o.addProperty("name", name);
        store.save(GSON.toJson(o));
    }

    private static String str(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null; }
}
