package kfc.udp.client.update;
import kfc.udp.core.update.UpdateManifest;

import kfc.udp.client.KfcudpClient;
import kfc.udp.client.gui.room.RoomListScreen;
import kfc.udp.client.gui.update.ReleaseNotesScreen;
import kfc.udp.client.gui.update.UpdateTitleButton;
import kfc.udp.core.signaling.ModVersionCheck;
import kfc.udp.core.streamer.StreamerRelay;
import kfc.udp.core.config.P2PConfig;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
*///?} else {
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * "새 버전이 나왔다"를 사용자에게 알리는 곳 — 알림 통로는 여럿이고 전부 여기로 모인다.
 * <ul>
 *   <li><b>방장</b>: 서버를 재시작하면(version.json 은 시작할 때 읽는다) 방장 연결이 끊겼다 다시 붙고, 서버가 모드가 더 낮은 방장에게
 *       {@code {"notice":"update"}} 를 보낸다({@link #hint()}). 방장은 받은 최신 버전을 방 상태에 실어 접속자에게도 내려보낸다(P2PNet.RoomState).</li>
 *   <li><b>접속자</b>: 방장이 보낸 최신 버전(UpdateHint 패킷 — RoomState 가 아니라 따로 보낸다. 모양이 바뀌면 옛 모드와 섞인 방이 끊긴다)이 내 것보다 높으면 확인한다.</li>
 *   <li><b>방 목록</b>: 방 목록 응답 헤더(X-Mod-Version)가 내 것보다 높으면 확인한다(PublicRoomBrowser).</li>
 *   <li><b>방을 열 때·접속할 때</b>: {@link #gate()} — 서버에 지금 물어보고 채팅·토스트.</li>
 *   <li><b>타이틀·싱글플레이</b>: 10분마다 확인({@link #register}) — 방을 열었거나 접속했거나 방 목록을 보는 중이면 건너뛴다(위 통로가 이미 있다).</li>
 * </ul>
 * 신호(힌트)는 "새 버전이 있을 수 있다"일 뿐이다 — 언제나 서버의 서명된 매니페스트를 모드가 직접 확인한 뒤({@link ModVersionCheck#checkAsync})
 * 알리므로, 조작된 방장·서버가 가짜 업데이트를 띄울 수 없다. 힌트로 서버에 묻는 건 분당 한 번까지다.
 * 알림은 토스트 + 채팅(월드 안일 때) + 열려 있는 타이틀·방 목록 화면의 버튼·배너 갱신이고, 같은 버전의 토스트는 한 번만 띄운다.
 */
public final class UpdateNotifier {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-update");
    private static final long HINT_MIN_GAP_MS = 60_000;
    /** 타이틀·싱글플레이 주기 확인 — 시험할 때는 -Dkfcudp.update.poll.sec=<초> 로 줄인다. */
    private static final long POLL_SEC = Long.getLong("kfcudp.update.poll.sec", 600);

    /** 마지막으로 토스트를 띄운 버전(클라이언트 스레드 전용). */
    private static String announced = "";
    private static volatile long lastHintMs;
    /** 마지막으로 알린 시각 — 힌트와 관문(방 열기·접속)이 거의 동시에 와도 채팅·토스트를 두 번 띄우지 않게(클라이언트 스레드 전용). */
    private static long lastAnnounceMs;
    /** 채팅의 [업데이트]를 눌렀다 — 다음 틱에 업데이트 로그 화면을 연다(명령이 끝나며 채팅 화면이 닫히는 것과 겹치지 않게). */
    private static volatile boolean openRequested;

    private UpdateNotifier() {}

    /** 클라이언트 시작 때 한 번 — 채팅 클릭 명령, 화면 열기 틱, 10분 주기 확인을 건다. */
    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(literal("ip2p_update").executes(ctx -> {
                    LOG.info("[update] 채팅의 [업데이트]를 눌렀다 — 업데이트 로그 화면을 연다");
                    openRequested = true;
                    return 1;
                })));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!openRequested) return;
            openRequested = false;
            kfc.udp.core.update.UpdateManifest m = ModVersionCheck.update();
            if (m != null && ModVersionCheck.updatePending()) {
                ReleaseNotesScreen.openOffer(null, m);
                LOG.info("[update] 업데이트 로그 화면을 열었다 ({})", m.version());
            }
        });
        ScheduledExecutorService pool = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "instant-p2p-update-poll");
            t.setDaemon(true);
            return t;
        });
        pool.scheduleWithFixedDelay(() -> onClient(() -> {
            if (!shouldPoll()) return;
            LOG.info("[update] 주기 확인 — 타이틀·싱글플레이라 서버에 묻는다");
            ModVersionCheck.checkAsync(() -> onClient(UpdateNotifier::announce));
        }), POLL_SEC, POLL_SEC, TimeUnit.SECONDS);
    }

    /** 서버·방장이 "새 버전이 있을 수 있다"고 알렸다 — 분당 한 번까지만 서버에 확인하고, 새 버전이면 알린다. 어느 스레드에서든 부른다. */
    public static void hint(String why) {
        long now = System.currentTimeMillis();
        synchronized (UpdateNotifier.class) {
            if (now - lastHintMs < HINT_MIN_GAP_MS) return;
            lastHintMs = now;
        }
        LOG.info("[update] 새 버전 신호({}) — 서버에 확인한다", why);
        ModVersionCheck.checkAsync(() -> onClient(UpdateNotifier::announce));
    }

    /**
     * 방 목록 응답 헤더·방장이 알려 준 최신 버전 문자열 — 내 것보다 높고 아직 그 버전을 모르면 확인한다. 값은 믿지 않고 확인의 계기로만 쓴다.
     * 이미 그 버전의 업데이트를 알고 있으면(서명 확인됨) 다시 묻지 않는다.
     */
    public static void hintVersion(String latest) {
        if (latest == null || latest.isBlank() || ModVersionCheck.compare(P2PConfig.MOD_VERSION, latest) >= 0) return;
        kfc.udp.core.update.UpdateManifest known = ModVersionCheck.update();
        if (known != null && ModVersionCheck.compare(known.version(), latest) >= 0) return;
        hint("최신 버전 " + latest);
    }

    /** 방장이 알려 준 최신 버전(UpdateHint 패킷) — 내 것보다 높으면 확인한다. */
    public static void onHostHint(String latest) {
        LOG.info("[update] 방장이 알려 준 최신 버전 {}", latest);
        hintVersion(latest);
    }

    /** 방을 열거나 방에 접속할 때 — 서버에 지금 물어보고, 새 버전이면 채팅과 토스트로 알린다(매번). */
    public static void gate() {
        ModVersionCheck.checkAsync(() -> onClient(() -> announceNow(true)));
    }

    /** 확인이 끝난 뒤(클라이언트 스레드) — 같은 버전의 토스트는 한 번만. */
    private static void announce() {
        announceNow(false);
    }

    private static void announceNow(boolean always) {
        if (!ModVersionCheck.isOutdated()) return;
        boolean pending = ModVersionCheck.updatePending();
        kfc.udp.core.update.UpdateManifest m = ModVersionCheck.update();
        String v = m != null ? m.version() : ModVersionCheck.latestVersion();
        boolean fresh = !v.equals(announced);
        long now = System.currentTimeMillis();
        if (fresh || (always && now - lastAnnounceMs > 5_000)) {
            announced = v;
            lastAnnounceMs = now;
            StreamerRelay.toast("instant-p2p.update.toast_title", "instant-p2p.update.toast_body", v);
            kfc.udp.client.room.HostCallbacks.notifyUpdateChat();
            LOG.info("[update] 새 버전 {} 을 알렸다 (서명 확인됨={})", v, pending);
        }
        refreshScreens();
        if (kfc.udp.core.room.HostRoom.isRoomActive()) kfc.udp.client.moderation.ExpelManager.pushUpdateHint(); // 방장이면 접속자에게도 힌트를 보낸다
    }

    /** 지금 열려 있는 타이틀 화면에는 좌측 하단 버튼을, 방 목록 화면에는 배너를 바로 반영한다. */
    private static void refreshScreens() {
        //? if >=26.1 {
        /*Minecraft mc = Minecraft.getInstance();
        Screen s = kfc.udp.client.room.McClient.kfcudp$currentScreen(mc);
        if (s instanceof TitleScreen) UpdateTitleButton.addTo(s);
        else if (s instanceof RoomListScreen) s.resize(s.width, s.height);
        *///?} else {
        MinecraftClient mc = MinecraftClient.getInstance();
        Screen s = kfc.udp.client.room.McClient.kfcudp$currentScreen(mc);
        if (s instanceof TitleScreen) UpdateTitleButton.addTo(s);
        else if (s instanceof RoomListScreen) {
            // 화면을 다시 만들어 배너를 반영한다(창 크기가 바뀔 때와 같은 경로) — resize 의 인자가 1.21.11 부터 바뀌었다
            //? if >=1.21.11 {
            /*s.resize(s.width, s.height);
            *///?} else {
            s.resize(mc, s.width, s.height);
            //?}
        }
        //?}
    }

    /** 10분 주기 확인이 필요한 사람 — 타이틀·메뉴에 있거나 싱글플레이 중일 때만(방장·접속자·방 목록은 위의 즉시 통로가 있다). */
    private static boolean shouldPoll() {
        if (kfc.udp.core.room.HostRoom.isRoomActive()) return false;
        //? if >=26.1 {
        /*Minecraft mc = Minecraft.getInstance();
        boolean inGame = mc.level != null;
        boolean single = mc.getSingleplayerServer() != null;
        Screen s = kfc.udp.client.room.McClient.kfcudp$currentScreen(mc);
        *///?} else {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inGame = mc.world != null;
        boolean single = mc.getServer() != null;
        Screen s = kfc.udp.client.room.McClient.kfcudp$currentScreen(mc);
        //?}
        if (s instanceof RoomListScreen) return false;
        return !inGame || single; // 메뉴이거나 싱글플레이(남의 방·서버에 접속 중이면 건너뛴다)
    }

    // 클라이언트 명령 만들기 — Fabric API 가 26.x 에서 ClientCommandManager 를 ClientCommands 로 바꿨다
    //? if >=26.1 {
    /*private static LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) {
        return ClientCommands.literal(name);
    }
    *///?} else {
    private static LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) {
        return ClientCommandManager.literal(name);
    }
    //?}

    private static void onClient(Runnable r) {
        //? if >=26.1 {
        /*Minecraft.getInstance().execute(r);
        *///?} else {
        MinecraftClient.getInstance().execute(r);
        //?}
    }
}
