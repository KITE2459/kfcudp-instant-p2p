package kfc.udp.client;
import kfc.udp.client.room.*;
import kfc.udp.client.gui.room.PauseMenu;
import kfc.udp.core.room.HostRoom;
import kfc.udp.core.room.HostNotices;
import static kfc.udp.client.room.RoomHosting.*;
import static kfc.udp.client.room.McClient.*;
import static kfc.udp.client.gui.room.PauseMenu.*;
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
public class KfcudpClient implements ClientModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("instant-p2p");

    /** 지금 붙어있는 세션이 커스텀 방 접속자 세션인지 — JOIN 시점에 세팅,
     * DISCONNECT 시점에 읽고 리셋한다({@link #pendingRoomListRedirect} 참고). */
    private static volatile boolean activeSessionIsRoomGuest = false;
    /** 이번 접속 세션에서 이미 "차단한 유저가 접속했다"고 알린 플레이어 — 사람마다 한 번만(클라이언트 스레드 전용). */
    private static final java.util.Set<java.util.UUID> warnedBlockedPlayers = new java.util.HashSet<>();
    /** 커스텀 방 접속자로 있다가 나왔을 때 true로 세팅 — 다음에 바닐라 멀티플레이
     * 화면이 뜨는 순간(ScreenEvents.AFTER_INIT) 그 화면 대신 RoomListScreen으로
     * 바꿔치기하고 즉시 false로 되돌린다. 방장이 방을 닫아서 쫓겨난 경우도,
     * 직접 "연결 끊기"를 누른 경우도 똑같이 적용된다 — 강퇴/에러로 끊긴
     * 경우엔 DisconnectedScreen에서 사유를 먼저 보고 "서버 목록으로" 눌러야
     * 이 화면에 도달하므로, 사유 확인은 그대로 되면서 그 다음 목적지만 바뀐다. */
    private static volatile boolean pendingRoomListRedirect = false;
    /** 바로 앞에 초기화된 화면이 타이틀 화면이었는지(렌더 스레드 전용) — 타이틀에서 [멀티플레이]를 눌러 막 들어온 경우만 골라
     * 커스텀 방 탭부터 연다(AFTER_INIT 의 멀티플레이 화면 처리 주석 참고). */
    private static boolean kfcudp$lastInitWasTitle = false;

    /** 방 목록 화면이 떴으면 바꿔치기할 일이 없다 — 강퇴·접속 실패 화면의 [뒤로]는 방 목록으로 바로 돌아오므로(RoomListScreen.joinRoom
     * 이 자기 자신을 부모로 넘긴다), 남은 표시가 나중에 직접 연 멀티플레이 화면을 엉뚱하게 바꿔치기하지 않게 지운다. */
    public static void onRoomListShown() {
        pendingRoomListRedirect = false;
    }
    /** 멀티플레이 화면 탭 줄을 그리는 콜백 중 가장 최근 등록분 — AFTER_INIT 처리의 token 주석 참고(렌더 스레드 전용). */
    private static final java.util.Map<Screen, Object> kfcudp$tabRenderTokens = new java.util.WeakHashMap<>();


    // "Custom Room"/"Join Room" 버튼 — 예전엔 안전 경고 팝업을 먼저 보여 줬지만, 그 내용은 이용 동의서 첫 장으로 합쳤다. 동의는 두 화면에 들어가는 순간
    // — 커스텀 방 만들기·방 들어가기 화면에 들어갈 때 딱 한 번(PublicConsent.ask) 받는다.
    //? if >=26.1 {
    /*public static void kfcudp$openWithSafetyWarning(net.minecraft.client.Minecraft client, Screen parent, Screen target) {
        kfc.udp.client.gui.consent.PublicConsent.ask(parent, () -> client.setScreenAndShow(target));
    }
    *///?} else {
    public static void kfcudp$openWithSafetyWarning(MinecraftClient client, Screen parent, Screen target) {
        kfc.udp.client.gui.consent.PublicConsent.ask(parent, () -> client.setScreen(target));
    }
    //?}
    //? if >=26.1 {
    /*@Override
    public void onInitializeClient() {
        JreGuard.check(); // 취약한 Java 에서는 여기서 멈춘다
        kfc.udp.core.Core.install(new ClientCoreEnv());
        // ViaFabricPlus 가 있으면 방 목록에서 더 낮은 버전 방도 누를 수 있다(터널은 마크 트래픽을 그대로 나르므로 변환은 그쪽 일).
        kfc.udp.core.room.PublicRoomBrowser.joinsOlder = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("viafabricplus").isPresent();
        kfc.udp.core.hostlog.HostEventLog.setActive(kfc.udp.core.room.HostRoom::isRoomActive); // 방장 기록은 이 모드로 연 방에서만
        kfc.udp.core.streamer.StreamerRelay.refreshAndCheck(); // 방송인 권한이 있으면 중계 통신 강제를 한 번 켠다
        LOG.debug("[instant-p2p] QUIC transport initialized");
        LOG.info("[instant-p2p] signaling={}", kfc.udp.core.config.P2PConfig.SIGNALING_URL);
        kfc.udp.client.room.P2PNet.registerTypes();
        kfc.udp.client.moderation.ExpelManager.register();
        kfc.udp.client.hostlog.SignSnapshot.register(); // 로드된 간판의 변화를 메모리에 기록(신고할 때만 나간다)
        kfc.udp.client.hostlog.BookSnapshot.register(); // 보이는 책의 변화도 같다
        kfc.udp.server.HostEvents.register(); // 방장(서버) 쪽 사건 기록 — 블록 부수기·보관함 열기·사망(공개 방에서만 서버로 나간다)
        kfc.udp.core.hostlog.HostEventLog.start();   // 하트비트·블록 요약 타이머
        kfc.udp.client.room.RoomRoles.register();
        kfc.udp.server.ClientTickServer.register(); // 클라이언트 틱 따라가기(방장 쪽)
        kfc.udp.server.ClientTickServer.onFollowOn = s -> P2PBanManager.tellHostFb(s, "instant-p2p.msg.clienttick_warn",
                "Note: the p2p.ctick scoreboard is reported by each player's mod and can be forged — do not use it for rewards or limits.");
        kfc.udp.client.room.ClientTickSync.register();
        kfc.udp.client.room.SessionRosterEvents.register();
        kfc.udp.client.chatguard.ChatContextEvents.register();
        kfc.udp.client.update.UpdateNotifier.register(); // 새 버전 알림: 채팅 [업데이트] 명령·10분 주기 확인
        try { DevAuto.register(); } catch (NoClassDefFoundError ignored) { } // 개발 환경에서 -Dkfcudp.dev.auto 를 줄 때만 일한다 — 배포 jar 에는 이 클래스가 없다

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            // 앞 화면이 타이틀이었는지 먼저 받아 두고 이 화면으로 바꾼다 — 아래 분기가 일찍 return 해도 늘 갱신된다.
            boolean fromTitle = kfcudp$lastInitWasTitle;
            kfcudp$lastInitWasTitle = screen instanceof net.minecraft.client.gui.screens.TitleScreen;
            // 창 크기 변경 등으로 같은 화면에 AFTER_INIT이 다시 불릴 수 있다 —
            // 매번 새로 추가하면 버튼이 프레임마다 쌓이므로, 이전에 우리가 넣은
            // 버튼을 먼저 지우고 다시 그린다.
            java.util.List<net.minecraft.client.gui.components.AbstractWidget> previous = kfcudp$injectedWidgets.remove(screen);
            if (previous != null) Screens.getWidgets(screen).removeAll(previous);

            // 타이틀 화면 - 게임을 켜고 처음 한 번 "달라진 점" 또는
            // 업데이트 제안(ReleaseNotesScreen.onTitleScreen).
            // 일시정지 화면 처리(refreshPauseMenuWidgets)는 맨 앞에서 이 화면에 넣은 위젯을 지우므로 거기까지 가지 않고 끝낸다.
            if (screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
                kfc.udp.client.gui.update.UpdateTitleButton.addTo(screen); // 새 버전이 있으면 좌측 하단 "!" 버튼
                kfc.udp.client.gui.update.ReleaseNotesScreen.onTitleScreen(screen);
                return;
            }

            // 멀티플레이 화면 - 맨 위에 [커스텀 방 | 서버 목록] 탭 줄을 단다(gui.MultiplayerTabs 클래스 주석 참고).
            if (screen instanceof JoinMultiplayerScreen) {
                // 커스텀 방 접속자로 있다가 막 나온 거라면, 이 화면 대신 곧장
                // RoomListScreen으로 보낸다 — "멀티를 하다가 나왔는데 바닐라
                // 서버 목록에 떨어지는" 게 아니라 커스텀 방 목록으로 돌아가게.
                // 강퇴/에러로 끊긴 경우도 DisconnectedScreen에서 사유를 보고
                // "서버 목록으로"를 눌러야 여기 도달하므로, 사유 확인은 그대로다.
                if (pendingRoomListRedirect) {
                    pendingRoomListRedirect = false;
                    client.setScreenAndShow(new RoomListScreen(screen));
                    return;
                }
                // 타이틀 화면에서 [멀티플레이]를 눌러 막 들어왔으면 커스텀 방 탭부터 연다(2026-11-22 — 커스텀 방이 먼저 보이게). 방 목록 [필터]의 "서버 목록부터 보기"를 켠 사람은
                // 바닐라 서버 목록에 그대로 둔다. 끊기고 돌아온 경우의 화면은 이 설정과 상관없이 마지막에 쓴 쪽을 따른다(커스텀 방 접속이었으면 방 목록 —
                // pendingRoomListRedirect, 바닐라 서버였으면 서버 목록).
                // 같은 화면이 다시 init 되는 경우([서버 목록] 탭으로 돌아옴, 서버 추가·직접 연결 창에서 돌아옴, 창 크기 변경)와 바닐라
                // 서버에서 끊기고 돌아온 경우는 앞 화면이 타이틀이 아니라 서버 목록에 그대로 둔다. 동의가 없으면 동의서부터(취소하면 서버 목록).
                if (fromTitle && !kfc.udp.core.config.P2PConfig.isServerListFirst()) {
                    kfcudp$openWithSafetyWarning(client, screen, new RoomListScreen(screen));
                    return;
                }
                // 바닐라 제목("멀티플레이 플레이")은 탭 줄과 같은 높이라 숨긴다. 1.21.8 이하는 render가 title 필드를
                // y=20에 직접 그리고(그래서 필드를 빈 글자로 바꾼다), 1.21.9부터는 머리말의 글자 위젯이다(그래서 숨긴다).
                Component vanillaTitle = screen.getTitle();
                if (!vanillaTitle.getString().isEmpty()) {
                    for (net.minecraft.client.gui.components.AbstractWidget w : Screens.getWidgets(screen)) {
                        if (!(w instanceof Button) && vanillaTitle.equals(w.getMessage())) kfc.udp.client.gui.WidgetVis.visible(w, false);
                    }
                    ((kfc.udp.client.mixin.ui.ScreenTitleAccessor) screen).kfcudp$setTitle(Component.empty());
                }
                java.util.List<Button> tabs = kfc.udp.client.gui.room.MultiplayerTabs.buttons(scaledWidth, () -> { },
                        () -> kfcudp$openWithSafetyWarning(client, screen, new RoomListScreen(screen)));
                Screens.getWidgets(screen).addAll(tabs);
                // 바닐라 서버 목록을 탭 줄 바로 아래(BOTTOM)부터 시작하게 올린다 — 숨긴 제목 자리(32·33)의 틈을 없애 목록 위 구분선이
                // 탭 줄 구분선과 같은 줄에 오게 한다(방 목록 화면과 같은 모양). 아래 끝은 그대로 둔다. 창 크기가 바뀌면 바닐라가
                // 목록을 원래 자리로 되돌리지만 이 콜백도 다시 불려 다시 올린다.
                for (net.minecraft.client.gui.components.AbstractWidget w : Screens.getWidgets(screen)) {
                    if (w instanceof net.minecraft.client.gui.screens.multiplayer.ServerSelectionList list) {
                        list.updateSizeAndPosition(list.getWidth(), list.getBottom() - kfc.udp.client.gui.room.MultiplayerTabs.BOTTOM,
                                kfc.udp.client.gui.room.MultiplayerTabs.BOTTOM);
                    }
                }
                kfcudp$injectedWidgets.put(screen, new java.util.ArrayList<net.minecraft.client.gui.components.AbstractWidget>(tabs));
                // 탭 그림은 화면 그리기가 끝난 뒤에 얹는다. 창 크기가 바뀌면 이 콜백이 다시 등록될 수 있어서,
                // 가장 최근 등록분(token)만 그리게 해 두 번 겹쳐 그리지 않는다.
                Object token = new Object();
                kfcudp$tabRenderTokens.put(screen, token);
                kfc.udp.client.gui.ScreenHooks.afterDraw(screen, (s, context, mouseX, mouseY) -> {
                    if (kfcudp$tabRenderTokens.get(s) == token) {
                        kfc.udp.client.gui.room.MultiplayerTabs.render(context, client.font, s.width, mouseX, mouseY, false);
                    }
                });
                return;
            }

            refreshPauseMenuWidgets(client, screen);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (activeInviteCode == null) return;
            if (client.level == null || client.player == null) {
                cancelInvite();
                return;
            }

            // 26.2부터 바닐라 Multiplayer Options 화면에서 LAN을 직접 다시 닫을 수 있다 —
            // 그렇게 닫힌 경우도 우리 쪽 방/초대장을 같이 정리해야 한다.
            IntegratedServer publishCheckServer = client.getSingleplayerServer();
            if (publishCheckServer == null || !publishCheckServer.isPublished()) {
                client.player.sendSystemMessage(Component.translatable("instant-p2p.msg.invite_expired"));
                cancelInvite();
            }
        });

        // 이전 게스트를 내보내는 중이면 "떠났습니다" 메시지가 먼저 뜨도록,
        // 방장만 남을 때까지 새 방 오픈을 미뤄둔다.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingRoom == null) return;
            IntegratedServer server = client.getSingleplayerServer();
            if (server == null || server.getPlayerCount() <= 1 || System.currentTimeMillis() >= pendingRoomDeadline) {
                PendingRoom p = pendingRoom;
                pendingRoom = null;
                openRoomNow(client, p.gameMode(), p.maxPlayers(), p.allowCheats(),p.publicRoom(), p.title());
            }
        });

        // ESC 일시정지 화면의 인원 표시(N/M) 실시간 갱신 — PAUSE_REFRESH_INTERVAL_TICKS
        // 필드 주석 참고.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            net.minecraft.client.gui.screens.Screen screen = kfcudp$currentScreen(client);
            if (!(screen instanceof PauseScreen)) {
                pauseRefreshCooldown = 0;
                return;
            }
            if (--pauseRefreshCooldown > 0) return;
            pauseRefreshCooldown = PAUSE_REFRESH_INTERVAL_TICKS;
            refreshPauseMenuWidgets(client, screen);
        });

        // 새 초대장을 발급하는 순간 이전 게스트를 비동기로 내보내는 중이라
        // server.getPlayerCount()로는 "누가 들어왔는지"를 신뢰할 수 없다
        // (아직 안 나간 이전 게스트가 새 방의 참여자로 잘못 카운트됨).
        // 로그인 완료 이벤트로 실제 신규 참여만 감지한다.
        // 공개 방 목록의 인원(현재/최대) 표기 갱신용 — 위 마커 전송과 달리 매번(첫
        // 접속자뿐 아니라 계속) 걸어야 하므로 별개 리스너로 둔다. 실제 재발행은
        // PublicRoomAnnouncer가 디바운스하므로 여기서 매번 불러도 부담 없다.
        // 접속·퇴장 때마다 서버 스레드에서 실제 플레이어 목록을 다시 센다(P2PBanManager.syncPlayerCount) — GUI 스레드에서 읽지 않고, 증감으로 세지 않는다.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            kfc.udp.client.chatguard.ChatGuard.noteServer(server);
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            kfc.udp.client.moderation.AdmitGate.onJoin(server, handler.player); // 켜 둔 방이면 새 접속자는 관전으로 시작한다
            kfc.udp.core.hostlog.HostEventLog.join(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile())); // 방장 기록(공개 방만)
            P2PBanManager.syncPlayerCount(server, null);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            kfc.udp.client.chatguard.ChatGuard.forget(P2PBanManager.profileId(handler.player.getGameProfile())); // 채팅 도배 기록은 나가면 지운다
            kfc.udp.client.moderation.AdmitGate.onLeave(server, P2PBanManager.profileId(handler.player.getGameProfile()));
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            P2PBanManager.syncPlayerCount(server, handler.player);
            kfc.udp.core.hostlog.HostEventLog.leave(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile()));

        });

        // 커스텀 방(quic)으로 접속한 경우 월드 진입 시점에 직결인지 중계인지 알려준다.
        // 일반 서버 접속이면 활성 세션이 없으니 null → 아무 것도 안 뜸.
        // 동시에 이 세션이 커스텀 방 접속자 세션이었다는 걸 기억해 둔다
        // (DISCONNECT 시점에 읽어서 pendingRoomListRedirect 세팅용).
        // 내가 낸 신고의 결과 알림 — 게임을 켠 뒤 처음 월드에 들어갔을 때 한 번(ReportClient.checkResultsOnce).
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                kfc.udp.core.moderation.ReportClient.checkResultsOnce((acted, dismissed) ->
                        client.execute(() -> kfcudp$tell(client, Component.translatable("instant-p2p.msg.report_results", acted, dismissed)))));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            Boolean relay = QuicBridge.getActiveConnectionUsesRelay();
            if (relay == null || client.player == null) return;
            activeSessionIsRoomGuest = true;
            client.player.sendSystemMessage(Component.translatable(relay
                    ? "instant-p2p.msg.my_connection_relay"
                    : "instant-p2p.msg.my_connection_direct"));
            // 과거 버전이면 알린다 — 서버에 지금 물어보고(UpdateNotifier.gate) 답이 오면 채팅·토스트로.
            kfc.udp.client.update.UpdateNotifier.gate(); // 서버에 지금 물어보고 새 버전이면 채팅·토스트
            // 제작자·서포터·방송인이면 바로 아래에 본인 안내를 한 줄 더 — 나한테만 보인다.
            String roleKey = kfc.udp.core.room.Ranks.messageKey(client.player.getUUID());
            if (roleKey != null) {
                net.minecraft.network.chat.MutableComponent line = Component.translatable(roleKey);
                // 특혜가 꺼져 있으면(Ranks.PERKS_ENABLED) 괄호도 안 붙인다 — 안내와 실제가 달라지면 안 된다.
                if (kfc.udp.core.room.Ranks.hasPerk(client.player.getUUID())) line.append(Component.translatable("instant-p2p.msg.perk_note"));
                // 등급자(개발자·서포터·방송인 전부, ExpelManager.priority>0) 전원에게 공통 안내 —
                // 플레이어 차단 화면에서 강퇴·임시밴 권한이 있다는 걸 접속 즉시 알려준다.
                if (kfc.udp.core.room.Ranks.priority(client.player.getUUID()) > 0) {
                    line.append(Component.translatable("instant-p2p.msg.expel_note"));
                }
                client.player.sendSystemMessage(line);
            }
        });

        // 방장 쪽: 지금 접속 중인 플레이어를 기록한다 — 입장하려는 사람이 차단한 유저가 있는지
        // 접속 전에 확인하는 데 쓴다(RoomMembersProbe).
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> BanList.playerJoined(handler.player.getUUID()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> BanList.playerLeft(handler.player.getUUID()));

        // 내가 차단한 플레이어의 채팅은 안 보이게 한다.
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                sender == null || !BanList.isPlayerBanned(P2PBanManager.profileId(sender).toString()));

        // 차단한 유저가 들어온 순간(서버의 "joined the game" 메시지)에만 채팅으로 경고한다. 서버는 이 메시지를
        // 접속자 목록(UUID)보다 먼저 보내므로 0.1초 뒤 이름으로 목록을 찾아 UUID로 대조한다. 한 세션에 사람마다
        // 한 번만 — 나갔다 다시 들어와도 조용.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!activeSessionIsRoomGuest || overlay
                    || !(message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t)
                    || !t.getKey().startsWith("multiplayer.player.joined") || t.getArgs().length == 0) return;
            String name = t.getArgs()[0] instanceof Component c ? c.getString() : String.valueOf(t.getArgs()[0]);
            Minecraft mc = Minecraft.getInstance();
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                var info = mc.getConnection() != null ? mc.getConnection().getPlayerInfo(name) : null;
                if (info == null || mc.player == null) return;
                java.util.UUID id = P2PBanManager.profileId(info.getProfile());
                if (BanList.isPlayerBanned(id.toString()) && warnedBlockedPlayers.add(id)) {
                    mc.player.sendSystemMessage(Component.translatable("instant-p2p.msg.blocked_player_joined", name));
                }
            }, java.util.concurrent.CompletableFuture.delayedExecutor(100, java.util.concurrent.TimeUnit.MILLISECONDS, mc));
        });

        // ban/whitelist 명령어 등록 (리슨 서버에서도 동작)
        // 밴/화이트리스트/정원 체크는 PlayerManagerMixin → P2PBanManager.checkCanJoin 에서
        // LOGIN 단계에 처리한다. JOIN 이벤트에서 끊으면 이미 월드에 스폰된 뒤라
        // "joined the game" / "left the game" 로그가 남는다.
        P2PBanManager.registerCommands();
        P2PWhitelistManager.registerCommands();
        // 모드 차단 ↔ 바닐라 "채팅에서 숨기기" 연동 — 들어갈 때마다 차단 목록을 바닐라 숨김 목록에 다시 채운다.
        ChatHideSync.register();

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            reset();
            warnedBlockedPlayers.clear();
            // 커스텀 방 접속자 세션이었으면, 다음에 뜰 바닐라 멀티플레이 화면을
            // RoomListScreen으로 바꿔치기하도록 표시해 둔다(AFTER_INIT에서 소비).
            if (activeSessionIsRoomGuest) {
                activeSessionIsRoomGuest = false;
                pendingRoomListRedirect = true;
            }
        });

        // "Save and Quit to Title"로 월드를 닫을 때도 방 재생성과 똑같이 접속자에게
        // 정상 Disconnect 패킷("호스트가 방을 닫았습니다")을 먼저 보낸다. 이게 없으면
        // 바닐라가 네트워크 채널을 그냥 끊어버려서 접속자 쪽엔 "연결 끊김" 같은 날것의
        // 에러 화면이 뜬다 — closeRoomGracefully()의 주석 참고. JVM 자체는 안 죽으므로
        // cancelInvite()의 비동기 지연 종료가 끝까지 안전하게 실행된다.
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (activeInviteCode != null) cancelInvite();
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            QuicBridge.stop();
            QuicBridge.stopHost();
        }, "kfcudp-shutdown"));
    }
    *///?} else {

    @Override
    public void onInitializeClient() {
        JreGuard.check(); // 취약한 Java 에서는 여기서 멈춘다
        kfc.udp.core.Core.install(new ClientCoreEnv());
        // ViaFabricPlus 가 있으면 방 목록에서 더 낮은 버전 방도 누를 수 있다(터널은 마크 트래픽을 그대로 나르므로 변환은 그쪽 일).
        kfc.udp.core.room.PublicRoomBrowser.joinsOlder = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("viafabricplus").isPresent();
        kfc.udp.core.hostlog.HostEventLog.setActive(kfc.udp.core.room.HostRoom::isRoomActive); // 방장 기록은 이 모드로 연 방에서만
        kfc.udp.core.streamer.StreamerRelay.refreshAndCheck(); // 방송인 권한이 있으면 중계 통신 강제를 한 번 켠다
        LOG.debug("[instant-p2p] QUIC transport initialized");
        LOG.info("[instant-p2p] signaling={}", kfc.udp.core.config.P2PConfig.SIGNALING_URL);
        kfc.udp.client.room.P2PNet.registerTypes();
        kfc.udp.client.moderation.ExpelManager.register();
        kfc.udp.client.hostlog.SignSnapshot.register(); // 로드된 간판의 변화를 메모리에 기록(신고할 때만 나간다)
        kfc.udp.client.hostlog.BookSnapshot.register(); // 보이는 책의 변화도 같다
        kfc.udp.server.HostEvents.register(); // 방장(서버) 쪽 사건 기록 — 블록 부수기·보관함 열기·사망(공개 방에서만 서버로 나간다)
        kfc.udp.core.hostlog.HostEventLog.start();   // 하트비트·블록 요약 타이머
        kfc.udp.client.room.RoomRoles.register();
        kfc.udp.server.ClientTickServer.register(); // 클라이언트 틱 따라가기(방장 쪽)
        kfc.udp.server.ClientTickServer.onFollowOn = s -> P2PBanManager.tellHostFb(s, "instant-p2p.msg.clienttick_warn",
                "Note: the p2p.ctick scoreboard is reported by each player's mod and can be forged — do not use it for rewards or limits.");
        kfc.udp.client.room.ClientTickSync.register();
        kfc.udp.client.room.SessionRosterEvents.register();
        kfc.udp.client.chatguard.ChatContextEvents.register();
        kfc.udp.client.update.UpdateNotifier.register(); // 새 버전 알림: 채팅 [업데이트] 명령·10분 주기 확인
        try { DevAuto.register(); } catch (NoClassDefFoundError ignored) { } // 개발 환경에서 -Dkfcudp.dev.auto 를 줄 때만 일한다 — 배포 jar 에는 이 클래스가 없다

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            // 앞 화면이 타이틀이었는지 먼저 받아 두고 이 화면으로 바꾼다 — 아래 분기가 일찍 return 해도 늘 갱신된다.
            boolean fromTitle = kfcudp$lastInitWasTitle;
            kfcudp$lastInitWasTitle = screen instanceof net.minecraft.client.gui.screen.TitleScreen;
            // 창 크기 변경 등으로 같은 화면에 AFTER_INIT이 다시 불릴 수 있다 —
            // 매번 새로 추가하면 버튼이 프레임마다 쌓이므로, 이전에 우리가 넣은
            // 버튼을 먼저 지우고 다시 그린다.
            java.util.List<net.minecraft.client.gui.widget.ClickableWidget> previous = kfcudp$injectedWidgets.remove(screen);
            if (previous != null) Screens.getButtons(screen).removeAll(previous);

            // 타이틀 화면 - 26.1 분기 주석 참고.
            if (screen instanceof net.minecraft.client.gui.screen.TitleScreen) {
                kfc.udp.client.gui.update.UpdateTitleButton.addTo(screen); // 새 버전이 있으면 좌측 하단 "!" 버튼
                kfc.udp.client.gui.update.ReleaseNotesScreen.onTitleScreen(screen);
                return;
            }

            // 멀티플레이 화면 - 맨 위 탭 줄. 26.1 분기 주석 참고.
            if (screen instanceof MultiplayerScreen) {
                if (pendingRoomListRedirect) {
                    pendingRoomListRedirect = false;
                    client.setScreen(new RoomListScreen(screen));
                    return;
                }
                // 타이틀 화면에서 [멀티플레이]를 눌러 막 들어왔으면 커스텀 방 탭부터 연다(2026-11-22 — 커스텀 방이 먼저 보이게). 방 목록 [필터]의 "서버 목록부터 보기"를 켠 사람은
                // 바닐라 서버 목록에 그대로 둔다. 끊기고 돌아온 경우의 화면은 이 설정과 상관없이 마지막에 쓴 쪽을 따른다(커스텀 방 접속이었으면 방 목록 —
                // pendingRoomListRedirect, 바닐라 서버였으면 서버 목록).
                // 같은 화면이 다시 init 되는 경우([서버 목록] 탭으로 돌아옴, 서버 추가·직접 연결 창에서 돌아옴, 창 크기 변경)와 바닐라
                // 서버에서 끊기고 돌아온 경우는 앞 화면이 타이틀이 아니라 서버 목록에 그대로 둔다. 동의가 없으면 동의서부터(취소하면 서버 목록).
                if (fromTitle && !kfc.udp.core.config.P2PConfig.isServerListFirst()) {
                    kfcudp$openWithSafetyWarning(client, screen, new RoomListScreen(screen));
                    return;
                }
                Text vanillaTitle = screen.getTitle();
                if (!vanillaTitle.getString().isEmpty()) {
                    for (net.minecraft.client.gui.widget.ClickableWidget w : Screens.getButtons(screen)) {
                        if (!(w instanceof ButtonWidget) && vanillaTitle.equals(w.getMessage())) kfc.udp.client.gui.WidgetVis.visible(w, false);
                    }
                    ((kfc.udp.client.mixin.ui.ScreenTitleAccessor) screen).kfcudp$setTitle(Text.empty());
                }
                java.util.List<ButtonWidget> tabs = kfc.udp.client.gui.room.MultiplayerTabs.buttons(scaledWidth, () -> { },
                        () -> kfcudp$openWithSafetyWarning(client, screen, new RoomListScreen(screen)));
                Screens.getButtons(screen).addAll(tabs);
                // 바닐라 서버 목록을 탭 줄 바로 아래부터 시작하게 올린다. 26.1 분기 주석 참고.
                for (net.minecraft.client.gui.widget.ClickableWidget w : Screens.getButtons(screen)) {
                    if (w instanceof net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget list) {
                        list.position(list.getWidth(), list.getBottom() - kfc.udp.client.gui.room.MultiplayerTabs.BOTTOM,
                                kfc.udp.client.gui.room.MultiplayerTabs.BOTTOM);
                    }
                }
                kfcudp$injectedWidgets.put(screen, new java.util.ArrayList<net.minecraft.client.gui.widget.ClickableWidget>(tabs));
                Object token = new Object();
                kfcudp$tabRenderTokens.put(screen, token);
                ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, delta) -> {
                    if (kfcudp$tabRenderTokens.get(s) == token) {
                        kfc.udp.client.gui.room.MultiplayerTabs.render(context, client.textRenderer, s.width, mouseX, mouseY, false);
                    }
                });
                return;
            }

            refreshPauseMenuWidgets(client, screen);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (activeInviteCode == null) return;
            if (client.world == null || client.player == null) {
                cancelInvite();
                return;
            }

            // 바닐라에서 LAN을 직접 다시 닫을 수 있는 경우(향후 버전 대비) — 그렇게
            // 닫힌 경우도 우리 쪽 방/초대장을 같이 정리해야 한다.
            IntegratedServer publishCheckServer = client.getServer();
            if (publishCheckServer == null || !publishCheckServer.isRemote()) {
                client.player.sendMessage(Text.translatable("instant-p2p.msg.invite_expired"), false);
                cancelInvite();
            }
        });

        // 이전 게스트를 내보내는 중이면 "떠났습니다" 메시지가 먼저 뜨도록,
        // 방장만 남을 때까지 새 방 오픈을 미뤄둔다.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingRoom == null) return;
            IntegratedServer server = client.getServer();
            if (server == null || server.getCurrentPlayerCount() <= 1 || System.currentTimeMillis() >= pendingRoomDeadline) {
                PendingRoom p = pendingRoom;
                pendingRoom = null;
                openRoomNow(client, p.gameMode(), p.maxPlayers(), p.allowCheats(),p.publicRoom(), p.title());
            }
        });

        // ESC 일시정지 화면의 인원 표시(N/M) 실시간 갱신 — PAUSE_REFRESH_INTERVAL_TICKS
        // 필드 주석 참고.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!(client.currentScreen instanceof GameMenuScreen)) {
                pauseRefreshCooldown = 0;
                return;
            }
            if (--pauseRefreshCooldown > 0) return;
            pauseRefreshCooldown = PAUSE_REFRESH_INTERVAL_TICKS;
            refreshPauseMenuWidgets(client, client.currentScreen);
        });

        // 새 초대장을 발급하는 순간 이전 게스트를 비동기로 내보내는 중이라
        // server.getCurrentPlayerCount()로는 "누가 들어왔는지"를 신뢰할 수 없다
        // (아직 안 나간 이전 게스트가 새 방의 참여자로 잘못 카운트됨).
        // 로그인 완료 이벤트로 실제 신규 참여만 감지한다.
        // 공개 방 목록의 인원(현재/최대) 표기 갱신용 — 위 마커 전송과 달리 매번(첫
        // 접속자뿐 아니라 계속) 걸어야 하므로 별개 리스너로 둔다. 실제 재발행은
        // PublicRoomAnnouncer가 디바운스하므로 여기서 매번 불러도 부담 없다.
        // 접속·퇴장 때마다 서버 스레드에서 실제 플레이어 목록을 다시 센다(P2PBanManager.syncPlayerCount) — GUI 스레드에서 읽지 않고, 증감으로 세지 않는다.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            kfc.udp.client.chatguard.ChatGuard.noteServer(server);
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            kfc.udp.client.moderation.AdmitGate.onJoin(server, handler.player); // 켜 둔 방이면 새 접속자는 관전으로 시작한다
            kfc.udp.core.hostlog.HostEventLog.join(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile())); // 방장 기록(공개 방만)
            P2PBanManager.syncPlayerCount(server, null);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            kfc.udp.client.chatguard.ChatGuard.forget(P2PBanManager.profileId(handler.player.getGameProfile())); // 채팅 도배 기록은 나가면 지운다
            kfc.udp.client.moderation.AdmitGate.onLeave(server, P2PBanManager.profileId(handler.player.getGameProfile()));
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            P2PBanManager.syncPlayerCount(server, handler.player);
            kfc.udp.core.hostlog.HostEventLog.leave(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile()));

        });

        // 커스텀 방(quic)으로 접속한 경우 월드 진입 시점에 직결인지 중계인지 알려준다.
        // 일반 서버 접속이면 활성 세션이 없으니 null → 아무 것도 안 뜸.
        // 동시에 이 세션이 커스텀 방 접속자 세션이었다는 걸 기억해 둔다
        // (DISCONNECT 시점에 읽어서 pendingRoomListRedirect 세팅용).
        // 내가 낸 신고의 결과 알림 — 게임을 켠 뒤 처음 월드에 들어갔을 때 한 번(ReportClient.checkResultsOnce).
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                kfc.udp.core.moderation.ReportClient.checkResultsOnce((acted, dismissed) ->
                        client.execute(() -> kfcudp$tell(client, Text.translatable("instant-p2p.msg.report_results", acted, dismissed)))));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            Boolean relay = QuicBridge.getActiveConnectionUsesRelay();
            if (relay == null || client.player == null) return;
            activeSessionIsRoomGuest = true;
            client.player.sendMessage(Text.translatable(relay
                    ? "instant-p2p.msg.my_connection_relay"
                    : "instant-p2p.msg.my_connection_direct"), false);
            // 과거 버전이면 알린다 — 서버에 지금 물어보고(UpdateNotifier.gate) 답이 오면 채팅·토스트로.
            kfc.udp.client.update.UpdateNotifier.gate(); // 서버에 지금 물어보고 새 버전이면 채팅·토스트
            // 제작자·서포터·방송인이면 바로 아래에 본인 안내를 한 줄 더 — 나한테만 보인다.
            String roleKey = kfc.udp.core.room.Ranks.messageKey(client.player.getUuid());
            if (roleKey != null) {
                net.minecraft.text.MutableText line = Text.translatable(roleKey);
                // 특혜가 꺼져 있으면(Ranks.PERKS_ENABLED) 괄호도 안 붙인다 — 안내와 실제가 달라지면 안 된다.
                if (kfc.udp.core.room.Ranks.hasPerk(client.player.getUuid())) line.append(Text.translatable("instant-p2p.msg.perk_note"));
                // 등급자(개발자·서포터·방송인 전부, ExpelManager.priority>0) 전원에게 공통 안내 —
                // 플레이어 차단 화면에서 강퇴·임시밴 권한이 있다는 걸 접속 즉시 알려준다.
                if (kfc.udp.core.room.Ranks.priority(client.player.getUuid()) > 0) {
                    line.append(Text.translatable("instant-p2p.msg.expel_note"));
                }
                client.player.sendMessage(line, false);
            }
        });

        // 방장 쪽: 지금 접속 중인 플레이어를 기록한다 — 입장하려는 사람이 차단한 유저가 있는지
        // 접속 전에 확인하는 데 쓴다(RoomMembersProbe).
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> BanList.playerJoined(handler.player.getUuid()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> BanList.playerLeft(handler.player.getUuid()));

        // 내가 차단한 플레이어의 채팅은 안 보이게 한다.
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
                sender == null || !BanList.isPlayerBanned(P2PBanManager.profileId(sender).toString()));

        // 차단한 유저가 들어온 순간(서버의 "joined the game" 메시지)에만 채팅으로 경고한다. 서버는 이 메시지를
        // 접속자 목록(UUID)보다 먼저 보내므로 0.1초 뒤 이름으로 목록을 찾아 UUID로 대조한다. 한 세션에 사람마다
        // 한 번만 — 나갔다 다시 들어와도 조용.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!activeSessionIsRoomGuest || overlay
                    || !(message.getContent() instanceof net.minecraft.text.TranslatableTextContent t)
                    || !t.getKey().startsWith("multiplayer.player.joined") || t.getArgs().length == 0) return;
            String name = t.getArgs()[0] instanceof Text c ? c.getString() : String.valueOf(t.getArgs()[0]);
            MinecraftClient mc = MinecraftClient.getInstance();
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                var entry = mc.getNetworkHandler() != null ? mc.getNetworkHandler().getPlayerListEntry(name) : null;
                if (entry == null || mc.player == null) return;
                java.util.UUID id = P2PBanManager.profileId(entry.getProfile());
                if (BanList.isPlayerBanned(id.toString()) && warnedBlockedPlayers.add(id)) {
                    mc.player.sendMessage(Text.translatable("instant-p2p.msg.blocked_player_joined", name), false);
                }
            }, java.util.concurrent.CompletableFuture.delayedExecutor(100, java.util.concurrent.TimeUnit.MILLISECONDS, mc));
        });

        // ban/whitelist 명령어 등록 (리슨 서버에서도 동작)
        // 밴/화이트리스트/정원 체크는 PlayerManagerMixin → P2PBanManager.checkCanJoin 에서
        // LOGIN 단계에 처리한다. JOIN 이벤트에서 끊으면 이미 월드에 스폰된 뒤라
        // "joined the game" / "left the game" 로그가 남는다.
        P2PBanManager.registerCommands();
        P2PWhitelistManager.registerCommands();
        // 모드 차단 ↔ 바닐라 "채팅에서 숨기기" 연동 — 들어갈 때마다 차단 목록을 바닐라 숨김 목록에 다시 채운다.
        ChatHideSync.register();

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            reset();
            warnedBlockedPlayers.clear();
            // 커스텀 방 접속자 세션이었으면, 다음에 뜰 바닐라 멀티플레이 화면을
            // RoomListScreen으로 바꿔치기하도록 표시해 둔다(AFTER_INIT에서 소비).
            if (activeSessionIsRoomGuest) {
                activeSessionIsRoomGuest = false;
                pendingRoomListRedirect = true;
            }
        });

        // "Save and Quit to Title"로 월드를 닫을 때도 방 재생성과 똑같이 접속자에게
        // 정상 Disconnect 패킷("호스트가 방을 닫았습니다")을 먼저 보낸다. 이게 없으면
        // 바닐라가 네트워크 채널을 그냥 끊어버려서 접속자 쪽엔 "연결 끊김" 같은 날것의
        // 에러 화면이 뜬다 — closeRoomGracefully()의 주석 참고. JVM 자체는 안 죽으므로
        // cancelInvite()의 비동기 지연 종료가 끝까지 안전하게 실행된다.
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (activeInviteCode != null) cancelInvite();
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            QuicBridge.stop();
            QuicBridge.stopHost();
        }, "kfcudp-shutdown"));
    }
    //?}
}
