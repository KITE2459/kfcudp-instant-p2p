package kfc.udp.client.gui;

//? if >=26.1 {
/*import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.gui.screen.Screen;
//?}

/**
 * 이 모드로 방에 들어가기 전의 관문 — 초대코드 방이든 공개 방이든, 방 목록 화면에서 눌렀든 마인크래프트 기본 멀티플레이 화면에 {@code quic.코드} 를 직접 쳤든
 * 모든 접속이 ConnectScreenMixin 한 곳을 지나므로, 거기서 이용 동의서(안전 안내 포함)를 먼저 거친다. 동의한 계정이면 건너뛴다.
 * 동의 여부의 기준은 중계서버다(서버에 기록이 없으면 접속이 거절된다) — 여기는 매번 서버에 묻지 않으려는 이 PC의 확인일 뿐이다.
 * 취소(Esc/취소)하면 접속하지 않고 원래 화면으로 돌아간다.
 */
public final class JoinGate {

    private JoinGate() { }

    /** 접속 전에 보여 줄 게 남아 있는지. */
    public static boolean needed() {
        return !PublicConsent.has("join");
    }

    /** 동의서를 보여 주고, 동의하면 proceed(접속)를 실행한다. back 은 취소했을 때 돌아갈 화면. */
    public static void run(Screen back, Runnable proceed) {
        PublicConsent.ask(back, "join", proceed);
    }
}
