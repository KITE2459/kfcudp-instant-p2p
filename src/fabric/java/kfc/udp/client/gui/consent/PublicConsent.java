package kfc.udp.client.gui.consent;

import kfc.udp.client.gui.safety.SafetyWarningScreen;


//? if >=26.1 {
/*import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.gui.screen.Screen;
//?}


/**
 * 멀티플레이 이용 동의서(초대코드 방·공개 방 모두) — <b>딱 두 순간에, 한 번만</b> 받는다: ① 커스텀 방 만들기 화면에 들어갈 때 ② 방 들어가기(방 목록) 화면에 들어갈 때. 한 번 동의하면 둘 다 끝이다(방장·접속자 구분 없이 한 장).
 * 접속하는 순간·공개 허용을 켜는 순간에는 묻지 않는다 — 그 시점에 받으니 제대로 동의가 이뤄지지 않는 경우가 있었다.
 * [동의]를 누르면 이 PC 에 기록하고(계정별), 서버에는 정품 토큰과 함께 보낸다 — 서버가 토큰에서 계정을, 연결에서 IP 를 직접 읽어 적는다(consent.go).
 * 동의서 문구가 바뀌면 {@link kfc.udp.core.consent.ConsentStore#REV} 를 올린다 — 이전 판에 동의한 사람은 다시 본다.
 */
public final class PublicConsent {

    private PublicConsent() { }

    /**
     * 동의가 없으면 동의서를 띄우고, 끝까지 [동의]하면 서버에 기록한 뒤 afterAgree 를 실행한다. 이미 동의했으면 곧바로 실행한다.
     * 취소(Esc/취소)하면 parent 로 돌아갈 뿐 아무것도 기록하지 않는다.
     */
    public static void ask(Screen parent, Runnable afterAgree) {
        if (kfc.udp.core.consent.ConsentStore.hasAll()) {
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
            boolean ok = kfc.udp.core.consent.ConsentStore.agree();
            SafetyWarningScreen.runOnClient(() -> {
                if (ok) {
                    afterAgree.run();
                } else {
                    kfc.udp.core.streamer.StreamerRelay.toast("instant-p2p.consent.save_failed.title", "instant-p2p.consent.save_failed.body");
                }
            });
        }, "instant-p2p-consent");
        t.setDaemon(true);
        t.start();
    }

}
