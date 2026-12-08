package kfc.udp.client.gui.room;

import kfc.udp.client.*;
import kfc.udp.client.room.*;
import kfc.udp.client.gui.room.PauseMenu;
import kfc.udp.core.room.HostRoom;
import kfc.udp.core.room.HostNotices;
import static kfc.udp.client.KfcudpClient.*;
import static kfc.udp.core.room.HostRoom.*;
import static kfc.udp.core.room.GuestRoom.*;
import kfc.udp.core.moderation.AdmitList;
import kfc.udp.core.moderation.WhiteList;
import kfc.udp.core.moderation.BanList;

import kfc.udp.client.gui.room.CustomRoomScreen;
import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.client.moderation.P2PWhitelistManager;
import kfc.udp.core.quic.QuicBridge;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import kfc.udp.client.gui.room.RoomListScreen;
import kfc.udp.client.gui.room.RoomWizardScreen;
//? if >=26.1 {
/*import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
*///?} else {
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;
//?}
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/** 일시정지 화면(ESC)에 넣는 방 버튼·인원 표시. */
public final class PauseMenu {

    private PauseMenu() {}

    /**
     * ESC 일시정지 화면에 넣은 인원 표시(N/M)를 몇 tick마다 다시 그릴지 —
     * refreshPauseMenuWidgets는 화면이 처음 열릴 때(AFTER_INIT)만 불려서 그
     * 순간의 인원 스냅샷을 텍스트에 박아넣고 끝이었다. ESC를 연 채로 누가
     * 들고나거나(호스트 기준 현재 인원) 방장이 정원을 바꿔도(접속자 기준
     * 최대 인원 — applyRoomSettings의 RoomRoles.broadcast 재전송 참고) 화면을
     * 닫았다 다시 열어야만 반영되던 문제를 고친다. 매 tick 다시 그리긴
     * 아까우니(버튼까지 다 지웠다 다시 만듦) 10틱(0.5초)마다만 갱신한다.
     */
    public static final int PAUSE_REFRESH_INTERVAL_TICKS = 10;
    public static int pauseRefreshCooldown = 0;
    //? if >=26.1 {
    /*public static final java.util.Map<net.minecraft.client.gui.screens.Screen, java.util.List<net.minecraft.client.gui.components.AbstractWidget>>
            kfcudp$injectedWidgets = new java.util.WeakHashMap<>();
    *///?} else {
    public static final java.util.Map<net.minecraft.client.gui.screen.Screen, java.util.List<net.minecraft.client.gui.widget.ClickableWidget>>
            kfcudp$injectedWidgets = new java.util.WeakHashMap<>();
    //?}
    /**
     * 일시정지 화면(ESC)에 방장/접속자용 버튼을 넣는다 — ScreenEvents.AFTER_INIT과 0.5초마다 도는 인원 갱신
     * (PAUSE_REFRESH_INTERVAL_TICKS)에서 같은 화면 인스턴스에 대해 다시 불린다.
     * <p>
     * 방 버튼은 바닐라 버튼 그리드 안에 넣는다(2026-11-09 결정 — 예전엔 오른쪽 위 구석에 따로 떠 있었다).
     * <ul>
     * <li>1.21~26.1: "설정" 옆 칸은 바닐라가 LAN에 안 열린 싱글이면 "LAN으로 열기", 아니면 "신고하기"를 놓는
     *     한 칸이다. 그 칸을 방장은 방이 없으면 "방 만들기", 방이 열려 있으면 "방 설정 변경"으로, 접속자는
     *     "플레이어 차단"으로 바꾼다(바닐라 버튼은 숨긴다). 방이 열려 있으면 "나가기" 위에 [플레이어 차단 | 방 닫기]
     *     줄을 더한다.</li>
     * <li>26.2부터는 그 칸이 없다("설정 | 월드 옵션", 신고하기는 작은 아이콘) — 같은 버튼들을 "나가기" 위에 줄로 더한다.</li>
     * </ul>
     * 칸은 버전 분기 대신 번역 키(menu.shareToLan / menu.playerReporting)와 폭으로 찾는다 — 26.2+의 신고하기
     * 아이콘은 키가 같지만 폭이 좁아 걸러진다. 다시 불릴 때마다 숨긴 바닐라 버튼과 내린 위치를 먼저
     * 되돌리고(kfcudp$vanillaUndo) 새로 적용하므로 몇 번을 불러도 결과가 같다.
     * <p>
     * 인원 표시(N/M)·역할 표시·초대 코드 복사는 오른쪽 위에 그대로 둔다. 각 줄의 세로 위치는 앞줄이 실제로
     * 추가됐는지에 따라 누적(nextY)한다 — 고정 슬롯을 미리 다 잡아 두면 텍스트 한 줄짜리 인원 표시가 버튼 한 줄만큼
     * 자리를 차지해 아래 버튼이 바닐라 메뉴와 겹쳤다.
     */
    private static final java.util.Map<Screen, Runnable> kfcudp$vanillaUndo = new java.util.WeakHashMap<>();
    /** 바닐라 일시정지 그리드의 줄 간격(버튼 20 + 위 여백 4)과 두 칸 사이 간격(양옆 여백 4+4). */
    private static final int PAUSE_GRID_ROW_H = 24;
    private static final int PAUSE_GRID_GAP = 8;

    //? if >=26.1 {
    /*public static void refreshPauseMenuWidgets(Minecraft client, Screen screen) {
        java.util.List<net.minecraft.client.gui.components.AbstractWidget> previous = kfcudp$injectedWidgets.remove(screen);
        if (previous != null) Screens.getWidgets(screen).removeAll(previous);
        Runnable undo = kfcudp$vanillaUndo.remove(screen);
        if (undo != null) undo.run();

        if (!(screen instanceof PauseScreen gameMenu)) return;
        if (!gameMenu.showsPauseMenu()) return;

        boolean isHost = client.isLocalServer();
        // 접속자 쪽엔 방 만들기 버튼이 없으니, "커스텀 방에 접속자로 들어와 있는
        // 세션인지"는 활성 quic 연결 여부로 판별한다 — JOIN 메시지에서 쓰는
        // 것과 동일한 신호(QuicBridge.getActiveConnectionUsesRelay()).
        boolean isGuestSession = !isHost && QuicBridge.getActiveConnectionUsesRelay() != null;
        if (!isHost && !isGuestSession) return;
        boolean roomOpen = isHost && activeInviteCode != null;

        java.util.List<net.minecraft.client.gui.components.AbstractWidget> added = new java.util.ArrayList<>();
        java.util.List<Runnable> undos = new java.util.ArrayList<>();

        // 바닐라 그리드에서 바꿔 낄 칸(LAN으로 열기/신고하기)과 맨 아래 "나가기"(가장 넓은 버튼 중 가장 아래)를 찾는다.
        Button slot = null;
        Button quit = null;
        for (net.minecraft.client.gui.components.AbstractWidget w : Screens.getWidgets(screen)) {
            if (!(w instanceof Button b)) continue;
            if (b.getWidth() >= 60
                    && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && (t.getKey().equals("menu.shareToLan") || t.getKey().equals("menu.playerReporting"))) {
                slot = b;
            }
            if (quit == null || b.getWidth() > quit.getWidth()
                    || (b.getWidth() == quit.getWidth() && b.getY() > quit.getY())) {
                quit = b;
            }
        }

        // 플레이어 차단 — 방장·접속자 공통, 다른 사람이 들어올 수 있는 세션일 때만. 같은 월드에 있는 사람을 골라
        // 차단/해제한다(BlockedPlayersScreen 접속자 모드) — 채팅이 가려지고, 앞으로 내가 여는 방에도 못 들어온다.
        // 목록엔 지금 접속한 사람 다음에 이미 차단해 나간(밴된) 사람도 이어서 나오고, 접속자의 강퇴·임시밴 권한도
        // 이 화면 안에 있다(BlockedPlayersScreen 클래스 주석 참고).
        java.util.function.Supplier<Button> blockPlayersBtn = () -> Button.builder(
                        Component.translatable("instant-p2p.pause.block_players"),
                        button -> client.setScreenAndShow(new kfc.udp.client.gui.room.BlockedPlayersScreen(screen, true)))
                .build();

        // 방장은 추방 대상이 될 수 없다(ExpelManager 클래스 주석 참고) — 그래서 방 버튼을 잠글 이유가 없다.
        Button primary = isHost
                ? Button.builder(
                        Component.translatable(roomOpen ? "instant-p2p.custom_room.edit_title" : "instant-p2p.custom_room.title"),
                        button -> kfcudp$openWithSafetyWarning(client, screen,
                                roomOpen ? new CustomRoomScreen(screen) : new RoomWizardScreen(screen)))
                    .build()
                : blockPlayersBtn.get();

        java.util.List<java.util.List<Button>> rows = new java.util.ArrayList<>(); // 방장의 신고/차단은 오른쪽 위 초대코드 복사 아래로, 방 닫기는 방 설정 변경 화면으로 옮겼다

        if (slot != null) {
            Button hidden = slot;
            kfc.udp.client.gui.WidgetVis.visible(hidden, false);
            undos.add(() -> kfc.udp.client.gui.WidgetVis.visible(hidden, true));
            // 방장의 방 버튼·접속자의 신고/차단 버튼은 그리드에 두지 않고 오른쪽 위로 올린다(아래) — 바닐라 칸은 비워 둔다.
        }

        // "나가기"와 그 아래를 줄 수만큼 내리고, 비운 자리에 줄을 넣는다(한 개면 꽉 찬 폭, 두 개면 바닐라처럼 반씩).
        if (!rows.isEmpty() && quit != null) {
            int baseY = quit.getY();
            int shift = rows.size() * PAUSE_GRID_ROW_H;
            for (net.minecraft.client.gui.components.AbstractWidget w : Screens.getWidgets(screen)) {
                int y = w.getY();
                if (y < baseY) continue;
                w.setY(y + shift);
                // 그 사이 바닐라가 창 크기 변경 등으로 다시 배치했으면 그 위치를 존중한다 — 우리가 내린 자리 그대로일 때만 되돌린다.
                undos.add(() -> { if (w.getY() == y + shift) w.setY(y); });
            }
            int fullW = quit.getWidth();
            int halfW = (fullW - PAUSE_GRID_GAP) / 2;
            for (int i = 0; i < rows.size(); i++) {
                java.util.List<Button> row = rows.get(i);
                for (int c = 0; c < row.size(); c++) {
                    Button b = row.get(c);
                    b.setWidth(row.size() == 1 ? fullW : halfW);
                    b.setX(c == 0 ? quit.getX() : quit.getX() + fullW - halfW);
                    b.setY(baseY + i * PAUSE_GRID_ROW_H);
                    Screens.getWidgets(screen).add(b);
                    added.add(b);
                }
            }
        }
        if (!undos.isEmpty()) kfcudp$vanillaUndo.put(screen, () -> undos.forEach(Runnable::run));

        // ---- 오른쪽 위: 역할·인원 표시, 초대 코드 복사 ----
        int btnW = 100;
        int btnH = 20;
        int btnX = screen.width - btnW - 10;
        int nextY = 10;
        int rowGap = btnH + 2;
        // 신고/차단 버튼 자리 — 방장 쪽(방 설정 한 줄 + 인원 한 줄 + 초대코드 복사 한 줄 아래)과 접속자 쪽이 같은 자리에 오게 한 곳에서 정한다.
        int blockY = nextY + 2 * rowGap + 12;

        if (isGuestSession) {
            // 접속자가 제작자·서포터·방송인이면 역할을 표시한다 — 본인 화면에만 보인다.
            java.util.UUID me = client.player == null ? null : client.player.getUUID();
            // 역할 판정·순서·색은 전부 DevBadge에 맡긴다 — 여기서 직접 3분기를 늘어놓았다가
            // 개발자 → 방송인 → 서포터 순이 되어, 서포터 겸 방송인에게 "스트리머"라고 떴다
            // (DevBadge.roleSuffix 주석 참고).
            String roleKey = me == null ? null : kfc.udp.core.room.Ranks.pauseKey(me);
            if (roleKey != null) {
                ChatFormatting roleColor = DevBadge.roleColor(me);
                net.minecraft.client.gui.components.StringWidget roleText =
                        new net.minecraft.client.gui.components.StringWidget(
                                Component.translatable(roleKey).withStyle(roleColor),
                                client.font);
                roleText.setX(btnX + (btnW - roleText.getWidth()) / 2);
                roleText.setY(nextY + 2);
                // 개발자·서포터는 인원수 무시 특혜 설명까지 같이(특혜가 꺼져 있으면 그 줄은 안 붙인다 —
                // 안내와 실제가 달라지면 안 된다), 셋 다 공통으로 추방(ExpelManager) 안내를 붙인다.
                Component tooltipText = Component.translatable("instant-p2p.pause.expel_tooltip");
                if (kfc.udp.core.room.Ranks.hasPerk(me)) {
                    tooltipText = Component.translatable("instant-p2p.pause.role_tooltip")
                            .copy().append(Component.literal("\n")).append(tooltipText);
                }
                roleText.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tooltipText));
                Screens.getWidgets(screen).add(roleText);
                added.add(roleText);
                nextY += 12;
            }
        }

        // 방 만들기/설정 변경 버튼(방장) — 그리드가 아니라 오른쪽 위 맨 위에 둔다.
        if (isHost) {
            primary.setX(btnX);
            primary.setY(nextY);
            primary.setWidth(btnW);
            Screens.getWidgets(screen).add(primary);
            added.add(primary);
            nextY += rowGap;
        }

        // 접속자는 방 버튼이 없지만 인원 표시는 방장과 같은 높이에 둔다(신고/차단 버튼 자리 blockY 와 한 열로 맞는다).
        if (isGuestSession) nextY = Math.max(nextY, 10 + rowGap);

        // 인원 표시(N/M) — 버튼이 아니라 작은 흰색 그림자 텍스트로 표시한다. 방장은 직접 아는 값,
        // 접속자는 JOIN 시점에 몰래 받아 캐시해 둔 값(guestRoomMaxPlayers)을 쓴다.
        Integer current = null, max = null;
        if (roomOpen) {
            IntegratedServer server = client.getSingleplayerServer();
            if (server != null) {
                current = P2PBanManager.countedPlayers(server);
                max = activeMaxPlayers;
            }
        } else if (isGuestSession && guestRoomMaxPlayers > 0 && client.getConnection() != null) {
            // 개발자·서포터도 유령 취급하지 않고 그대로 센다(P2PBanManager.countedPlayers와 같은 규칙).
            current = client.getConnection().getOnlinePlayers().size();
            max = guestRoomMaxPlayers;
        }
        if (current != null) {
            net.minecraft.client.gui.components.StringWidget countText =
                    new net.minecraft.client.gui.components.StringWidget(
                            Component.translatable("instant-p2p.pause.player_count", current, max),
                            client.font);
            countText.setX(btnX + (btnW - countText.getWidth()) / 2);
            countText.setY(nextY + 2);
            Screens.getWidgets(screen).add(countText);
            added.add(countText);
            nextY += 12; // 텍스트 한 줄(9px) + 여백 — 버튼 한 줄(22px)보다 훨씬 얇다
        }

        // 접속자의 신고/차단 — 방장과 같은 자리(오른쪽 위, 인원 표시 아래)에 둔다.
        if (isGuestSession) {
            primary.setX(btnX);
            primary.setY(blockY);
            primary.setWidth(btnW);
            Screens.getWidgets(screen).add(primary);
            added.add(primary);
        }

        // 초대 코드 다시 복사 — 방장만(코드 자체는 안 보여준다).
        if (roomOpen) {
            String code = activeInviteCode;
            Button codeBtn = Button.builder(
                            Component.translatable("instant-p2p.pause.copy_invite").withStyle(ChatFormatting.YELLOW),
                            button -> client.keyboardHandler.setClipboard(code)
                    ).bounds(btnX, nextY, btnW, btnH).build();
            Screens.getWidgets(screen).add(codeBtn);
            added.add(codeBtn);
            nextY += rowGap;
            // 신고 / 차단 — 초대코드 복사 바로 아래(방장). 접속자도 같은 자리(blockY)에 둔다.
            Button blockBtn = blockPlayersBtn.get();
            blockBtn.setX(btnX);
            blockBtn.setY(blockY);
            blockBtn.setWidth(btnW);
            Screens.getWidgets(screen).add(blockBtn);
            added.add(blockBtn);
            nextY += rowGap;
        }

        kfcudp$injectedWidgets.put(screen, added);
    }
    *///?} else {
    public static void refreshPauseMenuWidgets(MinecraftClient client, Screen screen) {
        java.util.List<net.minecraft.client.gui.widget.ClickableWidget> previous = kfcudp$injectedWidgets.remove(screen);
        if (previous != null) Screens.getButtons(screen).removeAll(previous);
        Runnable undo = kfcudp$vanillaUndo.remove(screen);
        if (undo != null) undo.run();

        if (!(screen instanceof GameMenuScreen gameMenu)) return;
        if (!gameMenu.shouldShowMenu()) return;

        boolean isHost = client.isInSingleplayer();
        boolean isGuestSession = !isHost && QuicBridge.getActiveConnectionUsesRelay() != null;
        if (!isHost && !isGuestSession) return;
        boolean roomOpen = isHost && activeInviteCode != null;

        java.util.List<net.minecraft.client.gui.widget.ClickableWidget> added = new java.util.ArrayList<>();
        java.util.List<Runnable> undos = new java.util.ArrayList<>();

        // 바닐라 그리드에서 바꿔 낄 칸(LAN으로 열기/신고하기)과 맨 아래 "나가기"(가장 넓은 버튼 중 가장 아래)를 찾는다.
        ButtonWidget slot = null;
        ButtonWidget quit = null;
        for (net.minecraft.client.gui.widget.ClickableWidget w : Screens.getButtons(screen)) {
            if (!(w instanceof ButtonWidget b)) continue;
            if (b.getWidth() >= 60
                    && b.getMessage().getContent() instanceof net.minecraft.text.TranslatableTextContent t
                    && (t.getKey().equals("menu.shareToLan") || t.getKey().equals("menu.playerReporting"))) {
                slot = b;
            }
            if (quit == null || b.getWidth() > quit.getWidth()
                    || (b.getWidth() == quit.getWidth() && b.getY() > quit.getY())) {
                quit = b;
            }
        }

        // 플레이어 차단 — 26.1 분기 주석 참고.
        java.util.function.Supplier<ButtonWidget> blockPlayersBtn = () -> ButtonWidget.builder(
                        Text.translatable("instant-p2p.pause.block_players"),
                        button -> client.setScreen(new kfc.udp.client.gui.room.BlockedPlayersScreen(screen, true)))
                .build();

        // 방장은 추방 대상이 될 수 없다(ExpelManager 클래스 주석 참고) — 그래서 방 버튼을 잠글 이유가 없다.
        ButtonWidget primary = isHost
                ? ButtonWidget.builder(
                        Text.translatable(roomOpen ? "instant-p2p.custom_room.edit_title" : "instant-p2p.custom_room.title"),
                        button -> kfcudp$openWithSafetyWarning(client, screen,
                                roomOpen ? new CustomRoomScreen(screen) : new RoomWizardScreen(screen)))
                    .build()
                : blockPlayersBtn.get();

        java.util.List<java.util.List<ButtonWidget>> rows = new java.util.ArrayList<>(); // 방장의 신고/차단은 오른쪽 위 초대코드 복사 아래로, 방 닫기는 방 설정 변경 화면으로 옮겼다

        if (slot != null) {
            ButtonWidget hidden = slot;
            kfc.udp.client.gui.WidgetVis.visible(hidden, false);
            undos.add(() -> kfc.udp.client.gui.WidgetVis.visible(hidden, true));
            // 방장의 방 버튼·접속자의 신고/차단 버튼은 그리드에 두지 않고 오른쪽 위로 올린다(아래) — 바닐라 칸은 비워 둔다.
        }

        // "나가기"와 그 아래를 줄 수만큼 내리고, 비운 자리에 줄을 넣는다(한 개면 꽉 찬 폭, 두 개면 바닐라처럼 반씩).
        if (!rows.isEmpty() && quit != null) {
            int baseY = quit.getY();
            int shift = rows.size() * PAUSE_GRID_ROW_H;
            for (net.minecraft.client.gui.widget.ClickableWidget w : Screens.getButtons(screen)) {
                int y = w.getY();
                if (y < baseY) continue;
                w.setY(y + shift);
                // 그 사이 바닐라가 창 크기 변경 등으로 다시 배치했으면 그 위치를 존중한다 — 우리가 내린 자리 그대로일 때만 되돌린다.
                undos.add(() -> { if (w.getY() == y + shift) w.setY(y); });
            }
            int fullW = quit.getWidth();
            int halfW = (fullW - PAUSE_GRID_GAP) / 2;
            for (int i = 0; i < rows.size(); i++) {
                java.util.List<ButtonWidget> row = rows.get(i);
                for (int c = 0; c < row.size(); c++) {
                    ButtonWidget b = row.get(c);
                    b.setWidth(row.size() == 1 ? fullW : halfW);
                    b.setX(c == 0 ? quit.getX() : quit.getX() + fullW - halfW);
                    b.setY(baseY + i * PAUSE_GRID_ROW_H);
                    Screens.getButtons(screen).add(b);
                    added.add(b);
                }
            }
        }
        if (!undos.isEmpty()) kfcudp$vanillaUndo.put(screen, () -> undos.forEach(Runnable::run));

        // ---- 오른쪽 위: 역할·인원 표시, 초대 코드 복사 ----
        int btnW = 100;
        int btnH = 20;
        int btnX = screen.width - btnW - 10;
        int nextY = 10;
        int rowGap = btnH + 2;
        // 신고/차단 버튼 자리 — 방장 쪽(방 설정 한 줄 + 인원 한 줄 + 초대코드 복사 한 줄 아래)과 접속자 쪽이 같은 자리에 오게 한 곳에서 정한다.
        int blockY = nextY + 2 * rowGap + 12;

        if (isGuestSession) {
            // 접속자가 제작자·서포터·방송인이면 역할을 표시한다 — 본인 화면에만 보인다.
            java.util.UUID me = client.player == null ? null : client.player.getUuid();
            // 역할 판정·순서·색은 전부 DevBadge에 맡긴다(DevBadge.roleSuffix 주석 참고).
            String roleKey = me == null ? null : kfc.udp.core.room.Ranks.pauseKey(me);
            if (roleKey != null) {
                Formatting roleColor = DevBadge.roleColor(me);
                net.minecraft.client.gui.widget.TextWidget roleText =
                        new net.minecraft.client.gui.widget.TextWidget(
                                Text.translatable(roleKey).formatted(roleColor),
                                client.textRenderer);
                roleText.setX(btnX + (btnW - roleText.getWidth()) / 2);
                roleText.setY(nextY + 2);
                // 개발자·서포터는 인원수 무시 특혜 설명까지 같이(특혜가 꺼져 있으면 그 줄은 안 붙인다 —
                // 안내와 실제가 달라지면 안 된다), 셋 다 공통으로 추방(ExpelManager) 안내를 붙인다.
                Text tooltipText = Text.translatable("instant-p2p.pause.expel_tooltip");
                if (kfc.udp.core.room.Ranks.hasPerk(me)) {
                    tooltipText = Text.translatable("instant-p2p.pause.role_tooltip")
                            .copy().append(Text.literal("\n")).append(tooltipText);
                }
                roleText.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(tooltipText));
                Screens.getButtons(screen).add(roleText);
                added.add(roleText);
                nextY += 12;
            }
        }

        // 방 만들기/설정 변경 버튼(방장) — 그리드가 아니라 오른쪽 위 맨 위에 둔다.
        if (isHost) {
            primary.setX(btnX);
            primary.setY(nextY);
            primary.setWidth(btnW);
            Screens.getButtons(screen).add(primary);
            added.add(primary);
            nextY += rowGap;
        }

        // 접속자는 방 버튼이 없지만 인원 표시는 방장과 같은 높이에 둔다(신고/차단 버튼 자리 blockY 와 한 열로 맞는다).
        if (isGuestSession) nextY = Math.max(nextY, 10 + rowGap);

        Integer current = null, max = null;
        if (roomOpen) {
            IntegratedServer server = client.getServer();
            if (server != null) {
                current = P2PBanManager.countedPlayers(server);
                max = activeMaxPlayers;
            }
        } else if (isGuestSession && guestRoomMaxPlayers > 0 && client.getNetworkHandler() != null) {
            // 개발자·서포터도 유령 취급하지 않고 그대로 센다(P2PBanManager.countedPlayers와 같은 규칙).
            current = client.getNetworkHandler().getPlayerList().size();
            max = guestRoomMaxPlayers;
        }
        if (current != null) {
            net.minecraft.client.gui.widget.TextWidget countText =
                    new net.minecraft.client.gui.widget.TextWidget(
                            Text.translatable("instant-p2p.pause.player_count", current, max),
                            client.textRenderer);
            countText.setX(btnX + (btnW - countText.getWidth()) / 2);
            countText.setY(nextY + 2);
            Screens.getButtons(screen).add(countText);
            added.add(countText);
            nextY += 12;
        }

        // 접속자의 신고/차단 — 방장과 같은 자리(오른쪽 위, 인원 표시 아래)에 둔다.
        if (isGuestSession) {
            primary.setX(btnX);
            primary.setY(blockY);
            primary.setWidth(btnW);
            Screens.getButtons(screen).add(primary);
            added.add(primary);
        }

        // 초대 코드 다시 복사 — 방장만(코드 자체는 안 보여준다).
        if (roomOpen) {
            String code = activeInviteCode;
            ButtonWidget codeBtn = ButtonWidget.builder(
                            Text.translatable("instant-p2p.pause.copy_invite").formatted(Formatting.YELLOW),
                            button -> client.keyboard.setClipboard(code)
                    ).dimensions(btnX, nextY, btnW, btnH).build();
            Screens.getButtons(screen).add(codeBtn);
            added.add(codeBtn);
            nextY += rowGap;
            // 신고 / 차단 — 초대코드 복사 바로 아래(방장). 접속자도 같은 자리(blockY)에 둔다.
            ButtonWidget blockBtn = blockPlayersBtn.get();
            blockBtn.setX(btnX);
            blockBtn.setY(blockY);
            blockBtn.setWidth(btnW);
            Screens.getButtons(screen).add(blockBtn);
            added.add(blockBtn);
            nextY += rowGap;
        }

        kfcudp$injectedWidgets.put(screen, added);
    }
    //?}
}
