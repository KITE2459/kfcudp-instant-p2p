package kfc.udp.client.gui.update;

import kfc.udp.client.gui.DocScreen;
import kfc.udp.client.gui.safety.SafetyWarningScreen;
import kfc.udp.client.signaling.ModVersionCheck;
import kfc.udp.client.update.ModUpdater;
import kfc.udp.client.update.ReleaseNotes;
import kfc.udp.client.update.UpdateManifest;
import kfc.udp.client.util.P2PConfig;

//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
//?}

import java.util.List;

/**
 * 릴리스 노트 화면 — 두 가지로 뜬다.
 * <ul>
 *   <li><b>업데이트 제안</b>: 서명이 확인된 새 버전이 있을 때(타이틀 화면에서 한 번, 방 목록 배너를 누를 때). 내 버전 다음부터 새 버전까지
 *       놓친 버전의 노트를 전부 보여 주고 [업데이트]/[나중에]. 받는 중이면 진행률, 다 받으면 "다시 시작하면 적용" 을 제목 아래에 띄운다.</li>
 *   <li><b>달라진 점</b>: 업데이트 뒤 처음 켰을 때 한 번. 지난번에 쓰던 버전 다음부터 지금 버전까지의 노트를 jar 안 changelog.json 에서 읽는다.</li>
 * </ul>
 */
public final class ReleaseNotesScreen extends DocScreen {

    private final UpdateManifest manifest;
    /** 이 화면에서 [업데이트]를 눌렀다 — 다 받으면 재시작 카운트다운을 띄운다(지난번에 받아 둔 것이 READY 인 경우는 묻지 않고 다시 켜지 않는다). */
    private boolean installing;
    /** 타이틀 화면의 제안은 한 번만 — [나중에]를 눌렀는데 타이틀로 돌아올 때마다 다시 뜨면 귀찮다(방 목록 배너는 계속 남는다). */
    private static boolean offeredThisSession, titleChecked;

    private ReleaseNotesScreen(String titleKey, Screen parent, String markdown, UpdateManifest manifest) {
        super(titleKey, parent, markdown);
        this.manifest = manifest;
    }

    /** 업데이트 제안 — m 은 ModVersionCheck.update() 의 값(서명 확인·내 버전보다 높음). */
    public static void openOffer(Screen parent, UpdateManifest m) {
        List<ReleaseNotes.Entry> entries = ReleaseNotes.between(m.notes(), P2PConfig.MOD_VERSION, m.version());
        String md = "> " + tr("instant-p2p.update.offer_meta", P2PConfig.MOD_VERSION, m.version()) + "\n\n"
                + (entries.isEmpty() ? tr("instant-p2p.update.no_notes") : ReleaseNotes.markdown(entries));
        SafetyWarningScreen.open(new ReleaseNotesScreen("instant-p2p.update.title", parent, md, m));
    }

    private static void openWhatsNew(Screen parent, List<ReleaseNotes.Entry> entries) {
        String md = "> " + tr("instant-p2p.update.whats_new_meta", P2PConfig.MOD_VERSION) + "\n\n" + ReleaseNotes.markdown(entries);
        SafetyWarningScreen.open(new ReleaseNotesScreen("instant-p2p.update.whats_new_title", parent, md, null));
    }

    /**
     * 타이틀 화면이 뜰 때마다 불린다(KfcudpClient 의 ScreenEvents.AFTER_INIT). 처음 한 번만 일한다:
     * 버전이 올라간 뒤 처음이면 "달라진 점", 아니면 서버에 새 버전을 묻고 있으면 업데이트 제안. 화면 전환은 다음 틱으로 미룬다
     * (화면을 여는 도중에 다른 화면을 열지 않게).
     */
    public static void onTitleScreen(Screen title) {
        if (titleChecked) return;
        titleChecked = true;
        ModUpdater.resumePending(); // 지난번에 받아 두고 못 바꾼 jar 가 있으면 이번 종료 때 다시 바꾼다
        List<ReleaseNotes.Entry> news = whatsNew();
        if (!news.isEmpty()) {
            runOnClient(() -> openWhatsNew(title, news));
            ModVersionCheck.checkAsync(() -> { });
            return;
        }
        ModVersionCheck.checkAsync(() -> runOnClient(() -> {
            UpdateManifest m = ModVersionCheck.update();
            if (m != null && currentScreen() == title) UpdateTitleButton.addTo(title); // 이미 떠 있는 타이틀에 좌측 하단 버튼을 바로 단다
            if (m == null || offeredThisSession || !ModVersionCheck.updatePending() || currentScreen() != title) return;
            offeredThisSession = true;
            openOffer(title, m);
        }));
    }

    /** 지난번에 쓴 버전보다 올라갔으면 그 사이의 노트(놓친 버전 전부). 처음 깐 사람(설정 파일이 없던 사람)에게는 띄우지 않는다. */
    private static List<ReleaseNotes.Entry> whatsNew() {
        String seen = P2PConfig.lastSeenVersion();
        String now = P2PConfig.MOD_VERSION;
        if (now.equals(seen)) return List.of();
        boolean existingUser = P2PConfig.hadSettingsBefore();
        P2PConfig.setLastSeenVersion(now);
        if (seen.isEmpty() && !existingUser) return List.of();
        // 이 기능이 들어가기 전 버전에서 올라온 사람은 seen 이 비어 있다 — 그때는 지금 버전의 노트만 보여 준다.
        String from = seen.isEmpty() ? "0" : seen;
        List<ReleaseNotes.Entry> entries = ReleaseNotes.between(ReleaseNotes.bundled(), from, now);
        return seen.isEmpty() && !entries.isEmpty() ? List.of(entries.get(0)) : entries;
    }

    @Override
    protected List<Btn> buttons() {
        if (this.manifest == null) return List.of(new Btn(tr("gui.done"), true, this::back));
        return switch (ModUpdater.phase()) {
            case DOWNLOADING -> List.of(
                    new Btn(tr("instant-p2p.update.downloading", ModUpdater.percent()), false, () -> { }),
                    new Btn(tr("instant-p2p.update.later"), true, this::back));
            case READY -> List.of(new Btn(tr("gui.done"), true, this::back));
            case FAILED -> List.of(
                    new Btn(tr("instant-p2p.update.retry"), true, this::install),
                    new Btn(tr("instant-p2p.update.later"), true, this::back));
            case IDLE -> List.of(
                    new Btn(tr("instant-p2p.update.install"), true, this::install),
                    new Btn(tr("instant-p2p.update.later"), true, this::back));
        };
    }

    private void install() {
        this.installing = true;
        ModUpdater.start(this.manifest);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.installing && ModUpdater.phase() == ModUpdater.Phase.READY) {
            this.installing = false;
            SafetyWarningScreen.open(new RestartCountdownScreen());
        }
    }

    @Override
    protected String status() {
        if (this.manifest == null) return "";
        return switch (ModUpdater.phase()) {
            case READY -> tr("instant-p2p.update.ready", ModUpdater.readyVersion());
            case FAILED -> tr("instant-p2p.update.failed", ModUpdater.error());
            default -> "";
        };
    }

    //? if >=26.1 {
    /*private static void runOnClient(Runnable r) {
        Minecraft.getInstance().execute(r);
    }

    private static Screen currentScreen() {
        return kfc.udp.client.KfcudpClient.kfcudp$currentScreen(Minecraft.getInstance()); // 26.2 부터 필드가 바뀌었다 — 거기서 가른다
    }
    *///?} else {
    private static void runOnClient(Runnable r) {
        MinecraftClient.getInstance().execute(r);
    }

    private static Screen currentScreen() {
        return kfc.udp.client.KfcudpClient.kfcudp$currentScreen(MinecraftClient.getInstance());
    }
    //?}
}
