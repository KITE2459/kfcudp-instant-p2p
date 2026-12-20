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
    private static int rowTries, rowTick;
    /** 시험 전용 — -Dkfcudp.dev.sim=1: 방에 들어간 뒤 블록 놓기·표지판 글·책 서명을 실제 패킷으로 한다(전용 서버의 방장 기록 믹스인 시험용). 서버에서 op 를 먼저 줘야 한다. */
    private static final boolean SIM = Boolean.getBoolean("kfcudp.dev.sim");
    /** 시험 전용 — 방장이 방을 연 뒤 10초마다 이 명령어를 보낸다(-Dkfcudp.dev.hostcmd=admit+이름, 8번까지): 입장 허용 같은 방장 명령을 자동으로 시험한다. */
    private static final String HOST_CMD = System.getProperty("kfcudp.dev.hostcmd", "").replace('+', ' ');
    private static int hostCmdTick;
    private static int simTick;
    /** 시험 전용 — 접속자가 방에 들어가고 이 틱 뒤에 일시정지 메뉴를 연다(-Dkfcudp.dev.pause=200). */
    private static final int PAUSE_AFTER_JOIN = Integer.getInteger("kfcudp.dev.pause", 0);
    private static int pauseTick;
    private static int joinedTick; // 접속자: 방에 들어간 뒤 지난 틱(0 이면 아직 안 들어갔다)

    private DevAuto() {}

    public static void register() {
        if (MODE.isEmpty()) return;
        LOG.info("[dev-auto] 켜짐 — {}", MODE);
        ClientTickEvents.END_CLIENT_TICK.register(DevAuto::fakeOutdated);
        ClientTickEvents.END_CLIENT_TICK.register(DevAuto::freeMouse); // 시험 클라이언트가 사용자의 마우스 커서를 잡지 않게 — 월드에 들어가 커서가 잡히면 매 틱 풀어 준다
        ClientTickEvents.END_CLIENT_TICK.register(DevAuto::skipUpgradePrompt); // 옛 마크 버전으로 만든 시험 세계를 새 버전이 열 때 뜨는 "백업 후 업그레이드" 확인 창을 "알고 있다"로 넘긴다
        if (MODE.equals("host")) {
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> { waitTicks = 100; if (SIM) simTick = 1; });
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (simTick > 0) sim(client, simTick++); // 방장 자신의 행동도 같은 믹스인으로 기록된다(-Dkfcudp.dev.sim=true)
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 동의를 기록하고 방을 연다");
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(() -> {
                        kfc.udp.client.room.HostCallbacks.devOpenRoom();
                        inviteLogTicks = 400;
                    });
                }
                if (reopenLeft > 0 && ++reopenTick % 100 == 0) { // -Dkfcudp.dev.reopen=N — 방을 N 번 더 열었다 닫는다(초대 코드 재생성 연타 시험: 중계 자리가 쌓이지 않는지)
                    reopenLeft--;
                    LOG.info("[dev-auto] 방 다시 열기 (남은 {})", reopenLeft);
                    kfc.udp.client.room.HostCallbacks.devOpenRoom();
                }
                if (PAUSE_AFTER_JOIN > 0 && kfc.udp.client.room.RoomHosting.devInviteCode() != null && ++pauseTick == PAUSE_AFTER_JOIN) openPause(client); // 방이 열린 뒤 방장 화면의 일시정지 메뉴(접속자 것과 같은 자리 비교용)
                if (!HOST_CMD.isEmpty() && kfc.udp.client.room.RoomHosting.devInviteCode() != null && (hostCmdTick > 0 || hasGuest(client)) && ++hostCmdTick % 200 == 0 && hostCmdTick <= 1600) {
                    LOG.info("[dev-auto] 방장 명령어: {}", HOST_CMD.split(";")[Math.min(hostCmdTick / 200, HOST_CMD.split(";").length) - 1]);
                    String[] seq = HOST_CMD.split(";");
                    String step = seq[Math.min(hostCmdTick / 200, seq.length) - 1]; // ";" 로 이어 쓰면 차례로, 마지막 것은 반복
                    if (step.startsWith("@")) devAction(client, step); else act(client, null, step);
                }
                if (inviteLogTicks > 0 && --inviteLogTicks % 20 == 0) { // 초대 코드는 방이 열린 뒤에 생긴다 — 생길 때까지 1초마다 본다(최대 약 20초)
                    String code = kfc.udp.client.room.RoomHosting.devInviteCode();
                    if (code != null) { LOG.info("[dev-auto] invite={}", code); inviteLogTicks = 0; }
                }
            });
        } else if (MODE.equals("pause")) { // 세계에 들어가 일시정지 메뉴를 연다 — 메뉴에 단 위젯(방 만들기·신고/차단 등)을 화면 그림으로 확인하는 시험용
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> waitTicks = 80);
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) openPause(client);
            });
        } else if (MODE.equals("list")) { // 공개 방 목록을 받아 로그로 남긴다(방 목록 화면 없이 PublicRoomBrowser 만 확인) — 8초마다 60번(인원수 변화를 따라 본다)
            waitTicks = 300;
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    var b = new kfc.udp.core.room.PublicRoomBrowser();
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
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(kfc.udp.client.room.HostCallbacks::devOpenRoomList);
                }
            });
        } else if (MODE.startsWith("roomjoin:")) { // 방 목록 화면을 열고 그 코드의 방 칸을 더블클릭한 것처럼 눌러 JoinChecks 를 거쳐 들어간다 — 화면에 시험용 입구를 두지 않으려고 리플렉션으로 누른다
            String code = MODE.substring(9).trim();
            waitTicks = 300;
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> actTicks = 160);
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (actTicks > 0 && --actTicks == 0 && (!SAY.isEmpty() || !CMD.isEmpty())) { // 들어온 뒤 채팅·명령어(join: 모드와 같다)
                    LOG.info("[dev-auto] 채팅·명령어를 보낸다");
                    act(client, SAY.isEmpty() ? null : SAY, CMD.isEmpty() ? null : CMD);
                }
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 방 목록 화면을 열고 {} 칸을 누른다", code);
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(kfc.udp.client.room.HostCallbacks::devOpenRoomList);
                    rowTries = 600; // 약 30초 — 목록에 방이 뜰 때까지
                }
                if (rowTries > 0 && waitTicks == 0 && ++rowTick % 20 == 0) {
                    rowTries -= 20;
                    if (clickRow(kfc.udp.client.room.McClient.kfcudp$currentScreen(client), code)) rowTries = 0;
                }
                watchScreen(kfc.udp.client.room.McClient.kfcudp$currentScreen(client));
            });
        } else if (MODE.startsWith("screen:")) { // 화면 하나를 열어 둔다(wizard·terms) — 모양을 스크린샷으로 볼 때
            waitTicks = 300;
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 화면을 연다 {}", MODE);
                    kfc.udp.client.room.HostCallbacks.devOpenScreen(MODE.substring(7));
                }
            });
        } else if (MODE.equals("act")) { // 아무 서버에 들어간 뒤(quickPlayMp) 채팅·명령어만 보낸다 — 전용 서버·프록시 시험용
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> actTicks = 160);
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (actTicks > 0 && --actTicks == 0 && (!SAY.isEmpty() || !CMD.isEmpty())) act(client, SAY.isEmpty() ? null : SAY, CMD.isEmpty() ? null : CMD);
            });
        } else if (MODE.startsWith("join:")) {
            String code = MODE.substring(5).trim();
            waitTicks = 300; // 타이틀 화면이 자리 잡을 때까지(약 15초)
            ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> { actTicks = 160; joinedTick = 1; if (SIM) simTick = 1; });
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (waitTicks > 0 && --waitTicks == 0) {
                    LOG.info("[dev-auto] 동의를 기록하고 방에 들어간다");
                    kfc.udp.client.gui.consent.PublicConsent.agreeForDev(() -> kfc.udp.client.room.HostCallbacks.devJoinRoom(code));
                }
                if (simTick > 0) sim(client, simTick++);
                if (actTicks > 0 && --actTicks == 0 && (!SAY.isEmpty() || !CMD.isEmpty())) {
                    LOG.info("[dev-auto] 채팅·명령어를 보낸다");
                    act(client, SAY.isEmpty() ? null : SAY, CMD.isEmpty() ? null : CMD);
                }
                if (PAUSE_AFTER_JOIN > 0 && joinedTick > 0 && ++joinedTick == PAUSE_AFTER_JOIN) openPause(client); // -Dkfcudp.dev.pause=<틱>: 접속자 화면의 일시정지 메뉴를 그림으로 볼 때
            });
        }
    }
    private static int outdatedTick;

    /** -Dkfcudp.dev.outdated=1.7.6[:link|:update] — 방 목록 업데이트 배너를 화면으로 볼 때: 켠 지 약 40초 뒤 "내 버전이 낡았다"는 답을 흉내 낸다(서버의 답은 그 전에 한 번 오고 끝난다). :link 면 받을 주소도 있다. */
    private static void fakeOutdated(Object client) {
        String v = System.getProperty("kfcudp.dev.outdated", "");
        if (v.isEmpty() || ++outdatedTick != 800) return;
        try {
            boolean link = v.endsWith(":link"), upd = v.endsWith(":update");
            if (link || upd) v = v.substring(0, v.lastIndexOf(':'));
            Class<?> c = Class.forName("kfc.udp.core.signaling.ModVersionCheck");
            if (upd) { // 서명 확인된 새 버전이 온 것처럼 — 타이틀·방 목록 좌측 하단 "!" 버튼을 화면으로 볼 때(받기는 되지 않는 가짜 주소)
                var u = c.getDeclaredField("update");
                u.setAccessible(true);
                u.set(null, new kfc.udp.core.update.UpdateManifest(v, java.net.URI.create("https://example.com/x.jar"), "0".repeat(64), 1000L, java.util.List.of()));
            }
            for (String[] f : new String[][] {{"latest", v}, {"url", link ? "https://example.com/" : ""}}) {
                var fld = c.getDeclaredField(f[0]);
                fld.setAccessible(true);
                fld.set(null, f[1]);
            }
            var o = c.getDeclaredField("outdated");
            o.setAccessible(true);
            o.set(null, Boolean.TRUE);
            if (upd) { // 이미 열려 있는 타이틀·방 목록에 바로 반영(실제로는 버전 확인이 끝났을 때 UpdateNotifier 가 한다)
                var m = Class.forName("kfc.udp.client.update.UpdateNotifier").getDeclaredMethod("refreshScreens");
                m.setAccessible(true);
                m.invoke(null);
            }
            LOG.info("[dev-auto] 배너 켬 {}", v);
        } catch (ReflectiveOperationException e) {
            LOG.warn("[dev-auto] 배너 켜기 실패: {}", e.toString());
        }
    }

    private static Object lastScreen;
    private static int watchTick;

    /** 화면이 바뀔 때마다 이름(경고 팝업이면 제목 키도)을 로그로 남기고, -Dkfcudp.dev.confirm=true 면 경고 팝업의 "계속"을 눌러 준다 — 시험이 어느 팝업이 떴는지 글로 확인한다. */
    private static void watchScreen(Object screen) {
        if (screen == null || ++watchTick % 10 != 0) return;
        String name = screen.getClass().getSimpleName();
        if (screen == lastScreen) return;
        String extra = "";
        try {
            if (name.equals("SafetyWarningScreen")) {
                var h = screen.getClass().getDeclaredField("heading");
                h.setAccessible(true);
                extra = " heading=" + h.get(screen);
                if (Boolean.getBoolean("kfcudp.dev.confirm")) {
                    var ok = screen.getClass().getDeclaredMethod("onAcceptClicked");
                    ok.setAccessible(true);
                    ok.invoke(screen);
                    extra += " (계속 누름)";
                }
            }
        } catch (ReflectiveOperationException e) {
            extra = " (읽기 실패 " + e + ")";
        }
        lastScreen = screen;
        LOG.info("[dev-auto] 화면 {}{}", name, extra);
    }

    /** 방 목록 화면(RoomListScreen)에서 그 코드의 칸을 더블클릭처럼 두 번 누른다(리플렉션). 눌렀으면 true. */
    private static boolean clickRow(Object screen, String code) {
        try {
            if (screen == null || !screen.getClass().getSimpleName().equals("RoomListScreen")) return false;
            var rows = screen.getClass().getDeclaredField("rowRoom");
            rows.setAccessible(true);
            Object[] arr = (Object[]) rows.get(screen);
            var click = screen.getClass().getDeclaredMethod("onRowClicked", int.class);
            click.setAccessible(true);
            for (int i = 0; arr != null && i < arr.length; i++) {
                if (arr[i] instanceof kfc.udp.core.room.PublicRoomBrowser.RoomEntry r && code.equals(r.code())) {
                    click.invoke(screen, i);
                    click.invoke(screen, i); // 250ms 안의 두 번째 = 더블클릭 → joinSelected → 서버에 아직 있는지 확인 → JoinChecks
                    LOG.info("[dev-auto] 방 칸을 눌렀다 {}", code);
                    return true;
                }
            }
        } catch (ReflectiveOperationException e) {
            LOG.warn("[dev-auto] 방 칸 누르기 실패: {}", e.toString());
        }
        return false;
    }

    /** 명령이 아닌 방장 동작: {@code @apply}(방 설정 변경) {@code @sim}(간판·책 놓기) {@code @wait} {@code @snapshot}(신고용 간판·책 읽기) {@code @close}(방 닫기). */
    //? if >=26.1 {
    /*private static void devAction(net.minecraft.client.Minecraft c, String step) {
        var mode = net.minecraft.world.level.GameType.SURVIVAL;
    *///?} else {
    private static void devAction(net.minecraft.client.MinecraftClient c, String step) {
        var mode = net.minecraft.world.GameMode.SURVIVAL;
    //?}
        switch (step) {
            case "@apply" -> LOG.info("[dev-auto] apply -> {} max={}", kfc.udp.client.room.RoomHosting.applyRoomSettings(c, mode, 6, true, false, "", true),
                    kfc.udp.core.room.HostRoom.getActiveMaxPlayers());
            case "@snapshot" -> LOG.info("[dev-auto] snapshot signs={} books={} info={}", kfc.udp.client.hostlog.SignSnapshot.capture(),
                    kfc.udp.client.hostlog.BookSnapshot.capture(), kfc.udp.client.room.RoomHosting.roomInfoJson());
            case "@close" -> {
                kfc.udp.client.room.RoomHosting.closeRoomFromMenu();
                LOG.info("[dev-auto] close -> active={}", kfc.udp.core.room.HostRoom.isRoomActive());
            }
            case "@sim" -> simTick = 1; // 시험용 간판·책 놓기를 다시(방장에게 명령 권한이 생긴 뒤)
            case "@wait" -> { }
            case "@players" -> kfc.udp.client.room.HostCallbacks.devOpenPlayers(); // 신고/차단 화면 — 모양을 그림으로 볼 때
            default -> LOG.warn("[dev-auto] 모르는 동작: {}", step);
        }
    }

    /** 접속자가 월드에 들어왔는가 — 방장 명령 시험은 그때부터 센다. */
    //? if >=26.1 {
    /*private static boolean hasGuest(net.minecraft.client.Minecraft c) {
        return c.level != null && c.level.players().size() > 1;
    }
    *///?} else {
    private static boolean hasGuest(net.minecraft.client.MinecraftClient c) {
        return c.world != null && c.world.getPlayers().size() > 1;
    }
    //?}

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

    /** 시험용 순서 — 돌 놓기 → 표지판 놓고 글 쓰기 → 책 서명. 틱은 방에 들어간 뒤부터 센다(서버에서 op 를 먼저 줘야 한다). */
    //? if >=26.1 {
    /*private static void sim(net.minecraft.client.Minecraft c, int tick) {
        switch (tick) {
            case 300 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:stone");
            case 340 -> simPlace(c, 1);
            case 380 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:oak_sign");
            case 420 -> simPlace(c, 2);
            case 460 -> simSend(c, signPacket(c.player.blockPosition().offset(2, 0, 0)));
            case 500 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:writable_book");
            case 540 -> simSend(c, new net.minecraft.network.protocol.game.ServerboundEditBookPacket(0, java.util.List.of("sim-page-1"), java.util.Optional.of("SimTitle")));
            // 모루: 모루를 놓고 → 칼을 넣고 → 이름을 바꿔 → 결과물을 꺼낸다
            case 600 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:anvil");
            case 640 -> simPlace(c, 3);
            case 660 -> act(c, null, "item replace entity @s hotbar.1 with minecraft:diamond_sword");
            case 700 -> simUse(c, 3);
            case 740 -> simClick(c, 31);
            case 750 -> simClick(c, 0);
            case 760 -> simSend(c, new net.minecraft.network.protocol.game.ServerboundRenameItemPacket("SimAnvil"));
            case 790 -> simClick(c, 2);
            default -> { }
        }
    }

    private static void simPlace(net.minecraft.client.Minecraft c, int dx) {
        if (c.player == null || c.gameMode == null) return;
        net.minecraft.core.BlockPos below = c.player.blockPosition().below().offset(dx, 0, 0);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(below).add(0, 0.5, 0), net.minecraft.core.Direction.UP, below, false);
        LOG.info("[dev-auto] sim place dx={} -> {}", dx, c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
    }

    // 26.3 에서 면(앞/뒤) 인자가 boolean 에서 SignTextSlot 으로 바뀌어 생성자를 인자 모양으로 고른다.
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.network.protocol.Packet<?> signPacket(net.minecraft.core.BlockPos pos) {
        String[] lines = {"simtext", "line2", "", ""};
        try {
            for (var k : net.minecraft.network.protocol.game.ServerboundSignUpdatePacket.class.getDeclaredConstructors()) {
                Class<?>[] pt = k.getParameterTypes();
                Object[] args = new Object[pt.length];
                int s = 0;
                boolean ok = true;
                for (int i = 0; i < pt.length && ok; i++) {
                    if (pt[i] == net.minecraft.core.BlockPos.class) args[i] = pos;
                    else if (pt[i] == boolean.class) args[i] = Boolean.TRUE;
                    else if (pt[i].isEnum()) args[i] = Enum.valueOf((Class) pt[i], "FRONT");
                    else if (pt[i] == String.class) args[i] = s < 4 ? lines[s++] : "";
                    else if (pt[i] == String[].class) args[i] = lines;
                    else if (java.util.List.class.isAssignableFrom(pt[i])) args[i] = java.util.List.of(lines);
                    else ok = false;
                }
                if (!ok) continue;
                k.setAccessible(true);
                return (net.minecraft.network.protocol.Packet<?>) k.newInstance(args);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("표지판 패킷 생성자를 못 찾았다");
    }

    // 이미 놓인 블록(dx 칸 옆)을 위에서 우클릭한다 — 모루면 화면이 열린다
    private static void simUse(net.minecraft.client.Minecraft c, int dx) {
        if (c.player == null || c.gameMode == null) return;
        net.minecraft.core.BlockPos at = c.player.blockPosition().offset(dx, 0, 0);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0, 0.5, 0), net.minecraft.core.Direction.UP, at, false);
        LOG.info("[dev-auto] sim use dx={} -> {}", dx, c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
    }

    // 열려 있는 화면(모루)의 칸을 집었다 놓는다 — 첫 클릭은 집기, 다음은 놓기, 결과 칸은 집어서 꺼내기
    private static void simClick(net.minecraft.client.Minecraft c, int slot) {
        if (c.player == null || c.gameMode == null) return;
        c.gameMode.handleContainerInput(c.player.containerMenu.containerId, slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, c.player);
        LOG.info("[dev-auto] sim click slot={}", slot);
    }

    private static void simSend(net.minecraft.client.Minecraft c, net.minecraft.network.protocol.Packet<?> packet) {
        LOG.info("[dev-auto] sim send {}", packet.getClass().getSimpleName());
        if (c.getConnection() != null) c.getConnection().send(packet);
    }
    *///?} else {
    private static void sim(net.minecraft.client.MinecraftClient c, int tick) {
        switch (tick) {
            case 300 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:stone");
            case 340 -> simPlace(c, 1);
            case 380 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:oak_sign");
            case 420 -> simPlace(c, 2);
            case 460 -> simSend(c, new net.minecraft.network.packet.c2s.play.UpdateSignC2SPacket(c.player.getBlockPos().add(2, 0, 0), true, "simtext", "line2", "", ""));
            case 500 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:writable_book");
            case 540 -> simSend(c, new net.minecraft.network.packet.c2s.play.BookUpdateC2SPacket(0, java.util.List.of("sim-page-1"), java.util.Optional.of("SimTitle")));
            // 모루: 모루를 놓고 → 칼을 넣고 → 이름을 바꿔 → 결과물을 꺼낸다
            case 600 -> act(c, null, "item replace entity @s weapon.mainhand with minecraft:anvil");
            case 640 -> simPlace(c, 3);
            case 660 -> act(c, null, "item replace entity @s hotbar.1 with minecraft:diamond_sword");
            case 700 -> simUse(c, 3);
            case 740 -> simClick(c, 31);
            case 750 -> simClick(c, 0);
            case 760 -> simSend(c, new net.minecraft.network.packet.c2s.play.RenameItemC2SPacket("SimAnvil"));
            case 790 -> simClick(c, 2);
            default -> { }
        }
    }

    private static void simPlace(net.minecraft.client.MinecraftClient c, int dx) {
        if (c.player == null || c.interactionManager == null) return;
        net.minecraft.util.math.BlockPos below = c.player.getBlockPos().down().add(dx, 0, 0);
        var hit = new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(below).add(0, 0.5, 0), net.minecraft.util.math.Direction.UP, below, false);
        LOG.info("[dev-auto] sim place dx={} -> {}", dx, c.interactionManager.interactBlock(c.player, net.minecraft.util.Hand.MAIN_HAND, hit));
    }

    // 이미 놓인 블록(dx 칸 옆)을 위에서 우클릭한다 — 모루면 화면이 열린다
    private static void simUse(net.minecraft.client.MinecraftClient c, int dx) {
        if (c.player == null || c.interactionManager == null) return;
        net.minecraft.util.math.BlockPos at = c.player.getBlockPos().add(dx, 0, 0);
        var hit = new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(at).add(0, 0.5, 0), net.minecraft.util.math.Direction.UP, at, false);
        LOG.info("[dev-auto] sim use dx={} -> {}", dx, c.interactionManager.interactBlock(c.player, net.minecraft.util.Hand.MAIN_HAND, hit));
    }

    // 열려 있는 화면(모루)의 칸을 집었다 놓는다 — 첫 클릭은 집기, 다음은 놓기, 결과 칸은 집어서 꺼내기
    private static void simClick(net.minecraft.client.MinecraftClient c, int slot) {
        if (c.player == null || c.interactionManager == null) return;
        c.interactionManager.clickSlot(c.player.currentScreenHandler.syncId, slot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, c.player);
        LOG.info("[dev-auto] sim click slot={}", slot);
    }

    private static void simSend(net.minecraft.client.MinecraftClient c, net.minecraft.network.packet.Packet<?> packet) {
        LOG.info("[dev-auto] sim send {}", packet.getClass().getSimpleName());
        if (c.getNetworkHandler() != null) c.getNetworkHandler().sendPacket(packet);
    }
    //?}

    /** -Dkfcudp.dev.wizard=true: 일시정지 메뉴 대신 방 만들기 마법사를 열고 인원 100·제목을 넣은 채 게임 단계 → 태그 → 게임 단계로 오간다(입력란 글자 밀림 확인용). */
    private static final boolean WIZARD = Boolean.getBoolean("kfcudp.dev.wizard");

    private static Object wizard() {
        try {
            Class<?> k = Class.forName("kfc.udp.client.gui.room.RoomWizardScreen");
            Object w = k.getConstructors()[0].newInstance((Object) null);
            java.lang.reflect.Field ff = k.getDeclaredField("form"); ff.setAccessible(true);
            Object form = ff.get(w);
            form.getClass().getField("maxPlayers").set(form, 100);
            form.getClass().getField("maxText").set(form, "100");
            form.getClass().getField("title").set(form, "Test title long");
            form.getClass().getField("publicRoom").set(form, true);
            Class<?> st = Class.forName("kfc.udp.core.room.WizardSteps$Step");
            java.lang.reflect.Method go = k.getDeclaredMethod("go", st); go.setAccessible(true);
            for (String n : new String[]{"GAME", "TAGS", "ROOM", "GAME", System.getProperty("kfcudp.dev.wizard.last", "GAME")}) go.invoke(w, Enum.valueOf((Class) st, n));
            return w;
        } catch (Exception e) { LOG.warn("[dev-auto] wizard 실패", e); return null; }
    }

    /** 일시정지 메뉴를 연다(-Dkfcudp.dev.auto=pause). */
    //? if >=26.1 {
    /*private static void openPause(net.minecraft.client.Minecraft c) {
        c.pauseGame(false);
        if (WIZARD) kfc.udp.client.room.McClient.kfcudp$setScreen(c, (net.minecraft.client.gui.screens.Screen) wizard());
    }
    *///?} else {
    private static void openPause(net.minecraft.client.MinecraftClient c) {
        c.openGameMenu(false);
        if (WIZARD) kfc.udp.client.room.McClient.kfcudp$setScreen(c, (net.minecraft.client.gui.screen.Screen) wizard());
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

    //? if >=26.2 {
    /*private static void skipUpgradePrompt(net.minecraft.client.Minecraft c) { skipUpgrade(c.gui.screen()); }
    *///?} else if >=26.1 {
    /*private static void skipUpgradePrompt(net.minecraft.client.Minecraft c) { skipUpgrade(c.screen); }
    *///?} else {
    private static void skipUpgradePrompt(net.minecraft.client.MinecraftClient c) { skipUpgrade(c.currentScreen); }
    //?}

    /** BackupConfirmScreen 의 확인 콜백(proceed(백업 여부, 캐시 삭제 여부))을 "백업 안 함"으로 부른다 — 이름만 보고 반사로 찾아 버전 분기를 만들지 않는다. */
    private static void skipUpgrade(Object screen) {
        if (screen == null || !screen.getClass().getSimpleName().equals("BackupConfirmScreen")) return;
        try {
            for (Class<?> k = screen.getClass(); k != null; k = k.getSuperclass()) {
                for (java.lang.reflect.Field f : k.getDeclaredFields()) {
                    for (java.lang.reflect.Method m : f.getType().getMethods()) {
                        if (m.getName().equals("proceed") && m.getParameterCount() == 2) {
                            f.setAccessible(true);
                            LOG.info("[dev-auto] 세계 업그레이드 확인 창을 넘긴다");
                            m.invoke(f.get(screen), false, false);
                            return;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            LOG.warn("[dev-auto] 업그레이드 확인 창을 못 넘겼다: {}", e.toString());
        }
    }
}
