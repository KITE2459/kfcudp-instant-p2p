package kfc.udp.client.gui.consent;

import kfc.udp.client.gui.DocScreen;
import kfc.udp.client.gui.safety.SafetyWarningScreen;
import kfc.udp.core.update.ReleaseNotes;

//? if >=26.1 {
/*import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.gui.screen.Screen;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 규칙 및 이용 약관 전문 화면 — 동의 창의 [전문 보기], 방 목록 아래 줄의 책 아이콘, 방 만들기 확인 단계의 [약관 보기]가 연다.
 * 그리기·스크롤·목차는 {@link DocScreen} 이 하고, 여기서는 본문을 고르고 아래 버튼 하나([완료], 동의 창에서 열었으면 [돌아가기])만 정한다.
 * <p>
 * 본문은 모드 안의 assets/instant-p2p/terms/&lt;언어&gt;.txt 다. 어느 파일을 읽을지는 lang 키 instant-p2p.terms.file 이 정한다 — 버전마다
 * 이름이 다른 언어 API 를 쓰지 않으려고. 우리 lang 이 없는 언어는 바닐라 번역 대체(en_us)를 따라 영어판을 읽는다. 형식은 DocScreen 주석 참고.
 * 확장자를 .md 로 하지 않은 것은 .gitignore 가 *.md 를 무시해 CI 빌드에서 빠지기 때문이다.
 */
public class TermsScreen extends DocScreen {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-terms");
    private static final Pattern FILE_CODE = Pattern.compile("[a-z]{2,3}_[a-z]{2,3}");

    private final Screen parent;
    private final boolean fromConsent, history;

    private TermsScreen(Screen parent, boolean fromConsent, boolean history) {
        super("instant-p2p.terms.title", parent, history ? ReleaseNotes.markdown(ReleaseNotes.bundled()) : load());
        this.parent = parent;
        this.fromConsent = fromConsent;
        this.history = history;
    }

    /** @param fromConsent 동의 창에서 열었으면 true — 아래 버튼이 [돌아가기]가 된다 */
    public TermsScreen(Screen parent, boolean fromConsent) {
        this(parent, fromConsent, false);
    }

    // 탭 — 약관 전문 / 업데이트 내역(jar 안 changelog.json, 지금 버전까지). 갈아타도 [완료]·Esc 는 처음 연 화면으로 돌아간다.
    @Override
    protected List<Btn> tabs() {
        Runnable swap = () -> SafetyWarningScreen.open(new TermsScreen(this.parent, this.fromConsent, !this.history));
        return List.of(new Btn(tr("instant-p2p.terms.tab_terms"), this.history, swap),
                new Btn(tr("instant-p2p.terms.tab_history"), !this.history, swap));
    }

    /** 다른 화면이 버전 걱정 없이 여는 입구 — [완료]/[돌아가기]·Esc 는 parent 로 돌아간다(parent 의 상태는 그대로다). */
    public static void open(Screen parent, boolean fromConsent) {
        SafetyWarningScreen.open(new TermsScreen(parent, fromConsent));
    }

    @Override
    protected List<Btn> buttons() {
        return List.of(new Btn(tr(this.fromConsent ? "instant-p2p.terms.back" : "gui.done"), true, this::back));
    }

    private static String load() {
        String code = tr("instant-p2p.terms.file");
        List<String> tries = new ArrayList<>();
        if (FILE_CODE.matcher(code).matches()) tries.add(code); // 리소스 팩이 키를 덮어써도 terms 폴더 밖으로는 못 나가게
        tries.add("en_us");
        for (String c : tries) {
            try (InputStream in = TermsScreen.class.getResourceAsStream("/assets/instant-p2p/terms/" + c + ".txt")) {
                if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                LOG.warn("[terms] 약관 파일({})을 읽지 못했다: {}", c, e.toString());
            }
        }
        LOG.warn("[terms] 모드 안에 약관 파일이 없다(언어 {})", code);
        return tr("instant-p2p.terms.load_failed");
    }
}
