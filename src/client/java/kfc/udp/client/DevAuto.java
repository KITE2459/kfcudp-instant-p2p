package kfc.udp.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 개발 자동 시험 — 개발 클라이언트(runClient)를 사람이 만지지 않고 백그라운드로 돌려 "방 열기·방 접속" 흐름을 확인할 때 쓴다.
 * <b>개발 환경이면서</b> {@code -Dkfcudp.dev.auto=...} 를 준 때만 켜지고, 배포한 jar 에서는 아무 일도 하지 않는다(isDevelopmentEnvironment 가 거짓).
 * <ul>
 *   <li>{@code host} — 싱글플레이 세계에 들어온 뒤 몇 초 기다렸다가 이용 동의를 서버에 기록하고(실제 [동의] 버튼과 같은 경로) 초대 코드 방을 연다.
 *       열린 방의 코드는 로그에 {@code [dev-auto] invite=코드} 로 남긴다. 세계에 들어가는 건 {@code -PquickPlay="세계 이름"}(build.gradle.kts) 이 한다.</li>
 *   <li>{@code join:코드} — 타이틀 화면이 뜨고 몇 초 뒤 동의를 기록하고 그 코드의 방에 들어간다.</li>
 * </ul>
 */
public final class DevAuto {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-dev");
    private static final String MODE = FabricLoader.getInstance().isDevelopmentEnvironment()
            ? System.getProperty("kfcudp.dev.auto", "") : "";
    /** 세계에 들어온 뒤(host)·시작한 뒤(join) 이 틱만큼 기다린다 — 0 이면 대기 중이 아니다. */
    private static int waitTicks;
    private static int inviteLogTicks;
    private static int reopenLeft = Integer.getInteger("kfcudp.dev.reopen", 0);
    private static int reopenTick;
    /** 시험 전용 — 방에 들어간 뒤 채팅·명령어를 한 번 보낸다(-Dkfcudp.dev.say / -Dkfcudp.dev.cmd): 서버 어댑터의 방장 기록 시험용. */
    private static final String SAY = System.getProperty("kfcudp.dev.say", "").replace('+', ' '); // 공백은 + 로 적는다(JVM 인자가 공백으로 갈린다)
    private static final String CMD = System.getProperty("kfcudp.dev.cmd", "").replace('+', ' ');
    private static int actTicks;

    private DevAuto() {}

    public static void register() {
        if (MODE.isEmpty()) return;
        LOG.info("[dev-auto] 켜짐 — {}", MODE);
        ClientTickEvents.END_CLIENT_TICK.register(DevAuto::freeMouse); // 시험 클라이언트가 사용자의 마우스 커서를 잡지 않게 — 월드에 들어가 커서가 잡히면 매 틱 풀어 준다
        if (MODE.equals("host")) {
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> waitTicks = 100);
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 동의를 기록하고 방을 연다");
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(() -> {
                        KfcudpClient.devOpenRoom();
                        inviteLogTicks = 400;
                    });
                }
                if (reopenLeft > 0 && ++reopenTick % 100 == 0) { // -Dkfcudp.dev.reopen=N — 방을 N 번 더 열었다 닫는다(초대 코드 재생성 연타 시험: 중계 자리가 쌓이지 않는지)
                    reopenLeft--;
                    LOG.info("[dev-auto] 방 다시 열기 (남은 {})", reopenLeft);
                    KfcudpClient.devOpenRoom();
                }
                if (inviteLogTicks > 0 && --inviteLogTicks % 20 == 0) { // 초대 코드는 방이 열린 뒤에 생긴다 — 생길 때까지 1초마다 본다(최대 약 20초)
                    String code = KfcudpClient.devInviteCode();
                    if (code != null) { LOG.info("[dev-auto] invite={}", code); inviteLogTicks = 0; }
                }
            });
        } else if (MODE.equals("list")) { // 공개 방 목록을 받아 로그로 남긴다(방 목록 화면 없이 PublicRoomBrowser 만 확인) — 8초마다 60번(인원수 변화를 따라 본다)
            waitTicks = 300;
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    var b = new kfc.udp.client.room.PublicRoomBrowser();
                    b.start();
                    new Thread(() -> {
                        for (int n = 0; n < 60; n++) {
                            try { Thread.sleep(8000); } catch (InterruptedException ignored) { return; }
                            var snap = b.snapshot();
                            LOG.info("[dev-auto] list rooms={} {}", snap.rooms().size(),
                                    snap.rooms().stream().map(r -> r.code() + "|" + r.title() + "|" + r.hostNickname() + "|" + r.currentPlayers() + "/" + r.maxPlayers() + "|sameVersion=" + r.sameVersion()).toList());
                        }
                        b.stop();
                    }, "dev-auto-list").start();
                }
            });
        } else if (MODE.equals("roomlist")) { // 방 목록 화면을 열어 둔다 — 스크린샷으로 칸 모양을 본다
            waitTicks = 300;
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 방 목록 화면을 연다");
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(KfcudpClient::devOpenRoomList);
                }
            });
        } else if (MODE.startsWith("join:")) {
            String code = MODE.substring(5).trim();
            waitTicks = 300; // 타이틀 화면이 자리 잡을 때까지(약 15초)
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> actTicks = 160);
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 동의를 기록하고 방에 들어간다");
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(() -> KfcudpClient.devJoinRoom(code));
                }
                if (actTicks > 0 && --actTicks == 0 && (!SAY.isEmpty() || !CMD.isEmpty())) {
                    LOG.info("[dev-auto] 채팅·명령어를 보낸다");
                    act(client, SAY.isEmpty() ? null : SAY, CMD.isEmpty() ? null : CMD);
                }
            });
        }
    }
    //? if >=26.1 {
    /*private static void act(net.minecraft.client.Minecraft c, String chat, String cmd) {
        var h = c.getConnection();
        if (h == null) return;
        if (chat != null) h.sendChat(chat);
        if (cmd != null) h.sendCommand(cmd);
    }
    *///?} else {
    private static void act(net.minecraft.client.MinecraftClient c, String chat, String cmd) {
        var h = c.getNetworkHandler();
        if (h == null) return;
        if (chat != null) h.sendChatMessage(chat);
        if (cmd != null) h.sendChatCommand(cmd);
    }
    //?}

    /** 마우스 커서 잡기를 푼다 — 시험 창이 뒤에서 돌아도 사용자의 마우스가 마크 영역에 갇히지 않게. */
    //? if >=26.1 {
    /*private static void freeMouse(net.minecraft.client.Minecraft c) {
        if (c.mouseHandler.isMouseGrabbed()) c.mouseHandler.releaseMouse();
    }
    *///?} else {
    private static void freeMouse(net.minecraft.client.MinecraftClient c) {
        if (c.mouse.isCursorLocked()) c.mouse.unlockCursor();
    }
    //?}
}
