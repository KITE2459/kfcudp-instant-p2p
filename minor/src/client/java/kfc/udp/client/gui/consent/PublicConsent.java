package kfc.udp.client.gui.consent;

import kfc.udp.client.gui.safety.SafetyWarningScreen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kfc.udp.client.signaling.MojangAuth;
import kfc.udp.client.util.P2PConfig;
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
 * 멀티플레이 이용 동의서(초대코드 방·공개 방 모두) — <b>딱 두 순간에, 한 번만</b> 받는다: ① 커스텀 방 만들기 화면에 들어갈 때 ② 방 들어가기(방 목록) 화면에 들어갈 때. 한 번 동의하면 둘 다 끝이다(방장·접속자 구분 없이 한 장).
 * 접속하는 순간·공개 허용을 켜는 순간에는 묻지 않는다 — 그 시점에 받으니 제대로 동의가 이뤄지지 않는 경우가 있었다.
 * [동의]를 누르면 이 PC 에 기록하고(계정별), 서버에는 정품 토큰과 함께 보낸다 — 서버가 토큰에서 계정을, 연결에서 IP 를 직접 읽어 적는다(consent.go).
 * 동의서 문구가 바뀌면 {@link #REV} 를 올린다 — 이전 판에 동의한 사람은 다시 본다.
 */
public final class PublicConsent {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-consent");
    /** 동의서 판. 문구(lang 의 public_consent.*)를 바꾸면 올린다. */
    public static final int REV = 4; // 4: 네 쪽을 한 쪽 약식으로 줄이고 규칙·약관 전문(TermsScreen)을 [전문 보기]로 붙였다 — 새 출시 때 모두 다시 동의(서버 -consent-min-rev 도 4로). 3: 방장·접속자·공개 방 동의를 한 장으로 합치고 두 입구에서만 받는다
    private static final Path FILE = Path.of("config", "instant-p2p", "public_consent.json");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private PublicConsent() { }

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

    /**
     * 동의가 없으면 동의서를 띄우고, 끝까지 [동의]하면 서버에 기록한 뒤 afterAgree 를 실행한다. 이미 동의했으면 곧바로 실행한다.
     * 취소(Esc/취소)하면 parent 로 돌아갈 뿐 아무것도 기록하지 않는다.
     */
    public static void ask(Screen parent, Runnable afterAgree) {
        if (hasAll()) {
            afterAgree.run();
            return;
        }
        showPage(parent, 1, afterAgree);
    }

    // 한 쪽 약식(꼴드, 2026-11-15) — 네 쪽은 읽기 힘들고, 탐지 방식까지 자세히 쓰면 이용자는 겁을 먹고 범죄자는 피해 갈 길을 얻는다. 자세한 건 [전문 보기].
    private static final int PAGES = 1;

    /** n 번째 장을 띄운다 — 마지막 장만 [동의합니다], 나머지는 [다음]. 취소/Esc 는 어느 장에서든 parent 로 돌아가고 아무것도 기록하지 않는다. */
    private static void showPage(Screen parent, int n, Runnable afterAgree) {
        String k = "instant-p2p.public_consent.p" + n;
        boolean last = n == PAGES;
        SafetyWarningScreen.open(new SafetyWarningScreen(parent,
                k + ".title", k + ".body", 0xFFFFD866, 0xFF201800,
                last ? "instant-p2p.public_consent.agree" : "instant-p2p.public_consent.next",
                last ? () -> confirm(afterAgree) : () -> showPage(parent, n + 1, afterAgree),
                "instant-p2p.terms.open", page -> TermsScreen.open(page, true))); // [전문 보기] — 약관 화면의 [돌아가기]로 같은 쪽에 돌아온다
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

    /**
     * 동의를 <b>서버에 먼저</b> 기록하고(중계서버가 동의 여부를 쥔다 — 서버에 기록이 없으면 방을 열거나 들어갈 수 없다), 받아 준 뒤에만 이 PC 에 적고 afterAgree 를 실행한다.
     * 서버에 닿지 못하면 진행하지 않고 알림을 띄운다(어차피 서버에 닿지 않으면 방도 못 연다).
     */
    /** 개발 자동 시험(DevAuto) 전용 입구 — [동의] 버튼이 하는 일(서버에 기록 → 이 PC 에 기록 → afterAgree)을 화면 없이 한다. */
    public static void agreeForDev(Runnable afterAgree) {
        confirm(afterAgree);
    }

    private static void confirm(Runnable afterAgree) {
        Thread t = new Thread(() -> {
            boolean ok = post("host") && post("join"); // 서버가 역할별로 기록한다 — 한 번 동의로 둘 다 남긴다
            SafetyWarningScreen.runOnClient(() -> {
                if (ok) {
                    write("host");
                    write("join");
                    afterAgree.run();
                } else {
                    kfc.udp.client.streamer.StreamerRelay.toast("instant-p2p.consent.save_failed.title", "instant-p2p.consent.save_failed.body");
                }
            });
        }, "instant-p2p-consent");
        t.setDaemon(true);
        t.start();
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
