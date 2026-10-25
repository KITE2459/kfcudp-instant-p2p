package kfc.udp.client.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.signaling.P2PConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//? if >=26.1 {
/*import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.gui.screen.Screen;
//?}

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;

/**
 * 공개 방 기능 이용 동의서. 방장은 공개 방을 처음 켤 때("host"), 접속자는 공개 방 목록을 처음 쓸 때("join") 두 쪽짜리 동의서를 본다.
 * [동의]를 누르면 이 PC 에 기록하고(계정별), 서버에는 정품 토큰과 함께 보낸다 — 서버가 토큰에서 계정을, 연결에서 IP 를 직접 읽어 적는다(consent.go).
 * 동의서 문구가 바뀌면 {@link #REV} 를 올린다 — 이전 판에 동의한 사람은 다시 본다.
 */
public final class PublicConsent {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-consent");
    /** 동의서 판. 문구(lang 의 public_consent.*)를 바꾸면 올린다. */
    public static final int REV = 1;
    private static final Path FILE = Path.of("config", "instant-p2p", "public_consent.json");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private PublicConsent() { }

    /** 이 계정이 이 역할("host"|"join")로 현재 판 이상의 동의서에 동의했는지. */
    public static synchronized boolean has(String role) {
        String me = MojangAuth.currentUuidOrNull();
        if (me == null) return false;
        try {
            if (!Files.exists(FILE)) return false;
            JsonObject o = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject acc = o.has(me) ? o.getAsJsonObject(me) : null;
            return acc != null && acc.has(role) && acc.get(role).getAsInt() >= REV;
        } catch (Exception e) {
            return false; // 깨진 파일은 동의 없음으로 본다(다시 동의하면 새로 쓴다)
        }
    }

    /**
     * 동의가 없으면 동의서(두 쪽)를 띄우고, 끝까지 [동의]하면 기록한 뒤 afterAgree 를 실행한다. 이미 동의했으면 곧바로 실행한다.
     * 취소(Esc/취소)하면 parent 로 돌아갈 뿐 아무것도 기록하지 않는다.
     */
    public static void ask(Screen parent, String role, Runnable afterAgree) {
        if (has(role)) {
            afterAgree.run();
            return;
        }
        showPage(parent, role, 1, afterAgree);
    }

    private static final int PAGES = 4;

    /** n 번째 장을 띄운다 — 마지막 장만 [동의합니다], 나머지는 [다음]. 취소/Esc 는 어느 장에서든 parent 로 돌아가고 아무것도 기록하지 않는다. */
    private static void showPage(Screen parent, String role, int n, Runnable afterAgree) {
        String k = "instant-p2p.public_consent." + role + ".p" + n;
        boolean last = n == PAGES;
        SafetyWarningScreen.open(new SafetyWarningScreen(parent,
                k + ".title", k + ".body", 0xFFFFD866, 0xFF201800,
                last ? "instant-p2p.public_consent.agree" : "instant-p2p.public_consent.next",
                last ? () -> {
                    record(role);
                    afterAgree.run();
                } : () -> showPage(parent, role, n + 1, afterAgree)));
    }

    private static synchronized void write(String role) {
        String me = MojangAuth.currentUuidOrNull();
        if (me == null) return;
        try {
            JsonObject o = new JsonObject();
            if (Files.exists(FILE)) {
                try {
                    o = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (Exception ignored) {
                    // 깨졌으면 새로 쓴다
                }
            }
            JsonObject acc = o.has(me) && o.get(me).isJsonObject() ? o.getAsJsonObject(me) : new JsonObject();
            acc.addProperty(role, REV);
            acc.addProperty(role + "At", System.currentTimeMillis());
            o.add(me, acc);
            Files.createDirectories(FILE.getParent());
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("[consent] 동의 기록을 저장하지 못했다: {}", e.toString());
        }
    }

    /** 이 PC 에 기록하고, 서버에는 백그라운드로 알린다(실패하면 몇 번 다시 시도 — 서버 기록이 동의의 증빙이다). */
    private static void record(String role) {
        write(role);
        sync("POST", "", "{\"rev\":" + REV + ",\"role\":\"" + role + "\"}");
    }

    private static void sync(String method, String query, String body) {
        Thread t = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                try {
                    HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/consent" + query)))
                            .timeout(Duration.ofSeconds(10));
                    if (body != null) b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
                    else b.method(method, HttpRequest.BodyPublishers.noBody());
                    HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
                    if (res.statusCode() / 100 == 2) return;
                    if (res.statusCode() == 401 || res.statusCode() == 403) return; // 다시 해도 소용없다
                } catch (InterruptedException e) {
                    return;
                } catch (Exception ignored) {
                    // 네트워크 문제 — 다시 시도
                }
                try {
                    Thread.sleep(3_000L << i);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "instant-p2p-consent");
        t.setDaemon(true);
        t.start();
    }
}
