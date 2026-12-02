package kfc.udp.core.consent;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.signaling.MojangAuth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 이용 동의의 기록: 서버에 먼저 보내고, 받아 준 뒤에 이 PC 에 적는다. 화면은 클라이언트의 {@code PublicConsent}. */
public final class ConsentStore {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-consent");
    /** 동의서 판. 문구(lang 의 public_consent.*)를 바꾸면 올린다. */
    public static final int REV = 4; // 4: 네 쪽을 한 쪽 약식으로 줄이고 규칙·약관 전문(TermsScreen)을 [전문 보기]로 붙였다 — 새 출시 때 모두 다시 동의(서버 -consent-min-rev 도 4로). 3: 방장·접속자·공개 방 동의를 한 장으로 합치고 두 입구에서만 받는다
    private static final Path FILE = Path.of("config", "instant-p2p", "public_consent.json");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private ConsentStore() {}

    /** [동의]가 하는 일 — 서버에 역할별로 기록하고 둘 다 받아 주면 이 PC 에 적는다. 네트워크를 기다리므로 화면 스레드에서 부르지 않는다. */
    public static boolean agree() {
        if (!(post("host") && post("join"))) return false;
        write("host");
        write("join");
        return true;
    }

    /** 이 계정이 이 역할("host"|"join")로 현재 판 이상의 동의서에 동의했는지. */
    public static synchronized boolean has(String role) {
        String me = accountKey();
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
     * 이 PC 기록의 계정 키 — 기본 서버면 UUID 그대로(이미 동의한 사람의 기록을 그대로 쓴다), 다른 서버(-Dkfcudp.signaling: 테스트·로컬)면 UUID@서버 주소.
     * 동의는 서버마다 따로 기록되므로 이 PC 의 기록도 서버별로 나눈다 — 예전엔 운영 서버에서 동의한 기록이 새 서버에서도 "동의함"으로 읽혀
     * 동의서를 건너뛰었고, 기록이 없는 그 서버는 방 열기·접속을 need-consent 로 거절했다.
     */
    private static String accountKey() {
        String me = MojangAuth.currentUuidOrNull();
        return me == null || P2PConfig.isDefaultSignaling() ? me : me + "@" + P2PConfig.SIGNALING_HTTP_URL;
    }

    /** 방장·접속자 동의가 모두 있는지 — 서버가 역할별로 기록하므로 둘 다 본다. */
    public static boolean hasAll() {
        return has("host") && has("join");
    }

    private static synchronized void write(String role) {
        String me = accountKey();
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

    /** 서버가 동의 기록을 받아 주면 true — 일시적 실패는 몇 번 다시 시도한다. */
    private static boolean post(String role) {
        // 토큰부터 확보한다 — 동의서는 방을 열거나 방 목록을 보기 <b>전에</b> 뜨므로 이 시점엔 토큰이 아직 없을 수 있다(없는 채로 보내면 401 로 바로 실패했다).
        // 이 스레드는 백그라운드라 네트워크를 기다려도 화면은 멈추지 않는다. 이미 있으면 그대로 쓴다.
        if (MojangAuth.ensureToken() == null) {
            LOG.warn("[consent] 계정 확인(토큰)을 못 받아 동의를 서버에 기록하지 못했다: {}", MojangAuth.lastError());
            return false;
        }
        boolean renewed = false;
        for (int i = 0; i < 3; i++) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(MojangAuth.withToken(P2PConfig.SIGNALING_HTTP_URL + "/api/v1/consent")))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"rev\":" + REV + ",\"role\":\"" + role + "\"}"))
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() / 100 == 2) return true;
                if (res.statusCode() == 401 && !renewed) { // 서버 비밀값이 바뀌어 거절된 오래된 토큰 — 버리고 새로 받아 한 번만 다시 보낸다
                    renewed = true;
                    MojangAuth.invalidate();
                    if (MojangAuth.ensureToken() == null) return false;
                    continue;
                }
                if (res.statusCode() == 401 || res.statusCode() == 403 || res.statusCode() == 429) return false; // 다시 해도 소용없다
            } catch (InterruptedException e) {
                return false;
            } catch (Exception ignored) {
                // 네트워크 문제 — 다시 시도
            }
            try {
                Thread.sleep(1_000);
            } catch (InterruptedException e) {
                return false;
            }
        }
        return false;
    }

    /** 서버가 "동의가 필요하다"고 거절했다 — 이 PC 의 동의 기록(그 역할)을 지워서 다음 시도에 동의서가 다시 뜨게 한다. */
    public static synchronized void forget(String role) {
        String me = accountKey();
        if (me == null) return;
        try {
            if (!Files.exists(FILE)) return;
            JsonObject o = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!o.has(me) || !o.get(me).isJsonObject()) return;
            JsonObject acc = o.getAsJsonObject(me);
            acc.remove(role);
            acc.remove(role + "At");
            Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
            Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.warn("[consent] 동의 기록을 지우지 못했다: {}", e.toString());
        }
    }
}
