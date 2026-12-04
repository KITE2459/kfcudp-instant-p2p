package kfc.udp.client.room;

import kfc.udp.client.*;
import kfc.udp.client.room.*;
import kfc.udp.client.gui.room.PauseMenu;
import kfc.udp.core.room.HostRoom;
import kfc.udp.core.room.HostNotices;
import static kfc.udp.client.room.McClient.*;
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
/** 싱글 월드를 방으로 열고, 설정을 바꾸고, 닫는다. 상태는 core.room.HostRoom. */
public final class RoomHosting {

    private RoomHosting() {}

    //? if >=26.1 {
    /*public static GameType activeGameMode = GameType.ADVENTURE;
    *///?} else {
    public static GameMode activeGameMode = GameMode.ADVENTURE;
    //?}

    /** 개발 자동 시험(DevAuto) 전용 — 지금 열린 방의 초대 코드(없으면 null). */
    public static String devInviteCode() { return activeInviteCode; }

    /** 지금 이 클라이언트가 아는 방장 UUID — 내가 방장이면 내 UUID, 접속자면 JOIN 때 받아 둔 값. */
    public static java.util.UUID currentHostUuid() {
        if (activeInviteCode != null) {
            //? if >=26.1 {
            /*return net.minecraft.client.Minecraft.getInstance().getUser().getProfileId();
            *///?} else {
            return net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull();
            //?}
        }
        return guestHostUuid;
    }

    /** 서버의 호스트 로그에 보낼 방 설정(JSON). */
    public static String roomInfoJson() {
        String mode = activeGameMode == null ? null : activeGameMode.name().toLowerCase(java.util.Locale.ROOT);
        return infoJson(mode, activeInviteCode != null && isSignedChatEnforced());
    }

    //? if >=26.1 {
    /*public static GameType getActiveGameMode() { return activeGameMode; }
    public static boolean isSignedChatEnforced() {
        net.minecraft.server.MinecraftServer srv = Minecraft.getInstance().getSingleplayerServer();
        return srv != null && srv.enforceSecureProfile();
    }
    *///?} else {
    public static GameMode getActiveGameMode() { return activeGameMode; }
    public static boolean isSignedChatEnforced() {
        net.minecraft.server.MinecraftServer srv = MinecraftClient.getInstance().getServer();
        return srv != null && srv.shouldEnforceSecureProfile();
    }
    //?}

    // 바닐라 LAN 설정 화면(26.2 MultiplayerOptionsScreen / 26.3 WorldOptionsScreen)에서 접속자 관련 값을
    // 바꾸면 방 설정과 어긋난다 — IntegratedServerMaxPlayersMixin이 그 지점에서 이리로 밀어넣어 방 설정을
    // 같은 값으로 맞춘다. 방이 안 열려 있으면 그냥 바닐라 동작이라 건드리지 않는다.
    //? if >=26.2 {
    /*public static void syncGuestCheatsFromVanilla(boolean allowCheats) {
        if (activeInviteCode != null) { activeAllowCheats = allowCheats; QuicBridge.roomInfoChanged(); }
    }

    public static void syncGuestGameModeFromVanilla(GameType gameMode) {
        if (activeInviteCode != null && gameMode != null) { activeGameMode = gameMode; QuicBridge.roomInfoChanged(); }
    }
    *///?}

    /** 채널 설정 화면(ChannelScreen)에서 적용을 눌렀을 때 — 공개 중인 방이면 새 채널·규칙으로 다시 공지한다. */
    //? if >=26.1 {
    /*public static void republishForChannelChange(Minecraft client) {
        kfc.udp.client.moderation.ExpelManager.pushRoomState(); // 스트리머 채널은 비공개 방에서도 권한 조건이라 접속자에게 먼저 알린다
        String channel = kfc.udp.core.config.P2PConfig.getChannelKey();
        if (activeInviteCode == null || !activePublicRoom || client.player == null || channel.equals(activeChannel)) return;
        // publishPublicRoom(=PublicRoomAnnouncer.publish)이 채널 구성이 바뀐 걸 스스로 감지해 재접속한다 —
        // 여기서 먼저 내릴 필요 없다.
        QuicBridge.publishPublicRoom(activeInviteCode, activeTitle, client.player.getName().getString(),
                client.player.getUUID().toString(), activeGuestCount + 1, activeMaxPlayers);
        activeChannel = channel;
        // 적용 버튼을 누를 필요 없이 여기서 이미 끝났다는 걸 알린다 — 그게 안 보여서 "태그만 바꾸면
        // 적용이 안 된다"는 오해가 있었다. 채널 값 자체는 안 보여준다(가리기 기능이 있는 값이다).
        kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.channel_applied"));
    }
    *///?} else {
    public static void republishForChannelChange(MinecraftClient client) {
        kfc.udp.client.moderation.ExpelManager.pushRoomState(); // 스트리머 채널은 비공개 방에서도 권한 조건이라 접속자에게 먼저 알린다
        String channel = kfc.udp.core.config.P2PConfig.getChannelKey();
        if (activeInviteCode == null || !activePublicRoom || client.player == null || channel.equals(activeChannel)) return;
        // publishPublicRoom(=PublicRoomAnnouncer.publish)이 채널 구성이 바뀐 걸 스스로 감지해 재접속한다 —
        // 여기서 먼저 내릴 필요 없다.
        QuicBridge.publishPublicRoom(activeInviteCode, activeTitle, client.player.getName().getString(),
                client.player.getUuid().toString(), activeGuestCount + 1, activeMaxPlayers);
        activeChannel = channel;
        // 적용 버튼을 누를 필요 없이 여기서 이미 끝났다는 걸 알린다 — 그게 안 보여서 "태그만 바꾸면
        // 적용이 안 된다"는 오해가 있었다. 채널 값 자체는 안 보여준다(가리기 기능이 있는 값이다).
        kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.channel_applied"));
    }
    //?}
    /** 이전 게스트가 실제로 나갈 때까지 미뤄둔 방 오픈 파라미터. null이면 대기 중인 게 없음. */
    public static PendingRoom pendingRoom = null;
    /** 퇴장 대기 상한 — 이 시각이 지나면 남은 사람이 있어도 방을 연다(영영 안 열리는 것 방지). */
    public static long pendingRoomDeadline = 0;
    private static final long PENDING_ROOM_MAX_WAIT_MS = 5_000;

    //? if >=26.1 {
    /*public record PendingRoom(GameType gameMode, int maxPlayers, boolean allowCheats,
                                boolean publicRoom, String title) {}
    *///?} else {
    public record PendingRoom(GameMode gameMode, int maxPlayers, boolean allowCheats,
                                boolean publicRoom, String title) {}
    //?}
    /**
     * 접속 중인 <b>전원</b>의 탭 목록 표시 이름을 다시 보낸다.
     * <p>
     * 탭 목록 이름은 접속 시점에 딱 한 번만 계산돼 전송된다(DevBadgeMixin 클래스 주석 참고) —
     * 그 뒤에 배지가 달라지면 재전송 없이는 방이 닫힐 때까지 옛 배지가 그대로 남는다. 두 경우에 쓴다:
     * <ul>
     *   <li>방을 여는 순간 — 방장은 이미 싱글플레이로 로그인해 있던 상태에서 방만 여는 거라, 최초
     *       계산 시점엔 DevBadge.isHostPlayer가 아직 false였다. 그래서 방장 본인의 📶가 이름표·
     *       채팅엔 바로 붙어도(둘 다 매번 새로 계산됨) 탭 목록엔 안 붙었다.</li>
     *   <li>roles.json이 바뀌어 등급 배지가 달라졌을 때(RoomRoles.refreshForLogin).</li>
     * </ul>
     */
    //? if >=26.1 {
    /*public static void kfcudp$refreshTabList(net.minecraft.server.MinecraftServer server) {
        for (net.minecraft.server.level.ServerPlayer sp : server.getPlayerList().getPlayers()) {
            server.getPlayerList().broadcastAll(
                    new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(
                            net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, sp));
        }
    }
    *///?} else {
    public static void kfcudp$refreshTabList(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            server.getPlayerManager().sendToAll(
                    new net.minecraft.network.packet.s2c.play.PlayerListS2CPacket(
                            net.minecraft.network.packet.s2c.play.PlayerListS2CPacket.Action.UPDATE_DISPLAY_NAME, sp));
        }
    }
    //?}

    /** 방 터널을 여는 뒤 스레드 — 하나라서 여는 일끼리 겹치지 않는다. */
    private static final java.util.concurrent.ExecutorService OPENER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "instant-p2p-room-open");
        t.setDaemon(true);
        return t;
    });
    /** 지금 여는 중인 시도(없으면 null). 클라이언트 스레드가 바꾼다. */
    private static volatile Object openingAttempt;

    /**
     * CustomRoomScreen에서 Start 누를 때 호출
     */
    //? if >=26.1 {
    /*public static void startCustomRoom(Minecraft client,
                                       GameType gameMode, int maxPlayers, boolean allowCheats,
                                       boolean publicRoom, String title) {
    *///?} else {
    public static void startCustomRoom(MinecraftClient client,
                                       GameMode gameMode, int maxPlayers, boolean allowCheats,
                                       boolean publicRoom, String title) {
    //?}
        if (client.player == null) return;
        if (!kfc.udp.core.consent.ConsentStore.hasAll()) return; // 이용 동의서에 동의한 계정만 방을 연다(초대코드 방 포함 — 화면 밖 경로까지 막는다)
        // 방송인이면 중계 통신 강제 안내를 먼저 띄운다 — 계속하면 같은 인자로 다시 불리고, 그때는 여기를 그냥 지난다.
        if (kfc.udp.client.gui.safety.RelayNoticeScreen.gate(kfcudp$currentScreen(client),
                () -> startCustomRoom(client, gameMode, maxPlayers, allowCheats, publicRoom, title))) return;

        IntegratedServer server = kfcudp$hostServer(client);
        if (server == null) {
            kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.singleplay_only"));
            return;
        }

        if (openingAttempt != null) { // 앞서 누른 것이 아직 여는 중
            kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.room_opening"));
            return;
        }

        // 기존 초대 만료
        boolean closedPrevious = activeInviteCode != null;
        if (closedPrevious) {
            kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.prev_invite_expired"));
            cancelInvite();
        }

        // 방금 닫은 방의 게스트를 내보내는 중이면(퇴장 처리가 비동기라 바로 안 빠짐)
        // "떠났습니다" 메시지가 먼저 뜨도록 잠깐 기다렸다가 새 방을 연다. 예전엔 조건 없이
        // 기다려서, 바닐라 LAN으로 들어온 사람이 남아 있으면 방이 영영 안 열렸다.
        if (closedPrevious && kfcudp$playerCount(server) > 1) {
            pendingRoomDeadline = System.currentTimeMillis() + PENDING_ROOM_MAX_WAIT_MS;
            pendingRoom = new PendingRoom(gameMode, maxPlayers, allowCheats, publicRoom, title);
            kfcudp$setScreen(client, null);
            return;
        }

        openRoomNow(client, gameMode, maxPlayers, allowCheats, publicRoom, title);
    }

    //? if >=26.1 {
    /*public static void openRoomNow(Minecraft client,
                                     GameType gameMode, int maxPlayers, boolean allowCheats,
                                     boolean publicRoom, String title) {
    *///?} else {
    public static void openRoomNow(MinecraftClient client,
                                     GameMode gameMode, int maxPlayers, boolean allowCheats,
                                     boolean publicRoom, String title) {
    //?}
        if (client.player == null) return;
        if (!kfc.udp.core.consent.ConsentStore.hasAll()) return; // 이용 동의서에 동의한 계정만 방을 연다(초대코드 방 포함 — 화면 밖 경로까지 막는다)
        IntegratedServer server = kfcudp$hostServer(client);
        if (server == null) return;

        activeMaxPlayers = maxPlayers;
        BanList.setRoomMaxPlayers(maxPlayers);
        // 화이트리스트 on/off는 세션 간 안 남기고 방 열 때마다 꺼진 상태로 시작
        WhiteList.setEnabled(false);

        // openToLan: allowCheats 그대로 전달 (LAN 기본 동작)
        int lanPort = -1;
        if (!kfcudp$isPublished(server) && kfcudp$lanPort(server) == -1) {
            lanPort = kfcudp$freePort();
            kfcudp$publishServer(server, gameMode, allowCheats, lanPort);
        } else {
            // 바닐라 "Open to LAN"으로 이미 열려 있던 경우 — openToLan()을 다시 부르면
            // 포트 재바인드 시도로 실패해서 여기서 고른 설정이 그냥 무시된다.
            // Allow Commands / 게임모드 둘 다 값만 따로 적용한다.
            kfcudp$applyGuestCommandAccess(server, allowCheats);
            kfcudp$setGuestGameMode(server, gameMode);
        }
        // openToLan은 max player count를 안 건드리므로 바닐라 기본값(8)에 그대로 걸려 있다.
        // P2PBanManager.checkCanJoin은 여기서 정한 정원보다 낮은 경우에만 거부하고,
        // 통과시키면 PlayerManagerMixin이 취소하지 않아 바닐라 자체 정원 체크가 이어서 돈다.
        // 1.21.9+/26.x는 서버가 정원을 아예 안 들고 있어서(IntegratedServer#getMaxPlayerCount가
        // 8 하드코딩) 위 setRoomMaxPlayers를 IntegratedServerMaxPlayersMixin이 대신 읽어 간다 —
        // 실제로 값을 덮어써야 하는 건 1.21.5~1.21.8뿐이라 kfcudp$setMaxPlayers가 그것만 한다.
        kfcudp$setMaxPlayers(server, maxPlayers);
        final int finalPort = (lanPort == -1) ? kfcudp$lanPort(server) : lanPort;

        // ban/whitelist 명령어를 dispatcher에 재등록하고 모든 플레이어에게 커맨드 트리 갱신
        server.execute(() -> server.execute(() -> {
            P2PBanManager.reregisterToDispatcher(server);
            P2PWhitelistManager.reregisterToDispatcher(server);
            kfc.udp.client.moderation.P2POpManager.applyToServer(server); // config/instant-p2p/ops.json 의 사람들이 이 방에서 OP 가 된다
            kfcudp$sendCommandTrees(server);
        }));

        // 초대 코드 생성
        String code = generateCode();

        // 터널 열기(계정 확인·중계 자리·STUN·시그널링)는 네트워크를 기다리므로 뒤 스레드에서 한다 — 중계 서버가 응답이 없으면 화면이 27초 멈췄다.
        // 단계 순서(같은 소켓)는 startHost 안에서 그대로다. 결과가 오면 클라이언트 스레드에서 finishOpening 이 이어 받는다.
        Object attempt = new Object();
        openingAttempt = attempt;
        kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.room_opening"));
        kfcudp$closeScreenAndGrab(client);
        final String openTitle = title;
        OPENER.execute(() -> {
            Exception error = null;
            try {
                QuicBridge.startHost(code, "127.0.0.1:" + finalPort);
            } catch (Exception e) {
                LOG.error("[instant-p2p] Failed to start host: {}", e.getMessage(), e);
                error = e;
            }
            final Exception failed = error;
            final Object host = failed == null ? QuicBridge.currentHostToken() : null;
            client.execute(() -> {
                // 여는 사이에 월드를 나갔으면 방금 연 터널을 닫고 끝낸다(그 사이 새로 연 것은 건드리지 않는다).
                if (openingAttempt != attempt || client.player == null || kfcudp$hostServer(client) != server) {
                    if (openingAttempt == attempt) openingAttempt = null;
                    QuicBridge.stopHostIfCurrent(host);
                    return;
                }
                openingAttempt = null;
                if (failed != null) { // 원인(로그인 만료·모장·우리 서버·인터넷·차단·옛 버전)에 맞는 안내를 고른다.
                    kfcudp$tell(client, P2PBanManager.msgKey(HostNotices.startFailureKey(failed, kfc.udp.core.signaling.MojangAuth.failure())));
                    return;
                }
                finishOpening(client, server, code, gameMode, maxPlayers, allowCheats, publicRoom, openTitle);
            });
        });
    }

    //? if >=26.1 {
    /*private static void finishOpening(Minecraft client, IntegratedServer server, String code,
                                      GameType gameMode, int maxPlayers, boolean allowCheats,
                                      boolean publicRoom, String title) {
    *///?} else {
    private static void finishOpening(MinecraftClient client, IntegratedServer server, String code,
                                      GameMode gameMode, int maxPlayers, boolean allowCheats,
                                      boolean publicRoom, String title) {
    //?}
        kfc.udp.core.hostlog.HostEventLog.beatNow(); // 첫 하트비트를 바로 — 타이머를 기다리면 서버의 유예 시간(20초)을 넘길 수 있다
        // 방 제목을 비워뒀으면 "Room - 방장 닉네임" — 초대 코드는 목록·채팅에 드러나지 않게 쓰지 않는다.
        title = titleOrDefault(publicRoom, title, client.player.getName().getString());
        // 새로 여는 방이라 게스트는 아직 없다(startCustomRoom이 방장만 남을 때까지
        // 기다렸다가 여기로 옴) — activeGuestCount 필드 선언부 주석 참고.
        activeGuestCount = 0;
        if (publicRoom) {
            // 공개 방은 모장 계정 확인이 필요하다 — 봇으로 방을 양산하는 트롤을 막기 위해서다
            // (MojangAuth 클래스 주석). 네트워크 왕복이라 별도 스레드에서 하고, 실패하면
            // 방은 그대로 열어 두되 목록에는 올리지 않고 이유를 알려 준다.
            final String pubTitle = title;
            final String pubName = client.player.getName().getString();
            final String pubUuid = kfcudp$uuid(client.player).toString();
            final int pubMax = maxPlayers;
            Thread authThread = new Thread(() -> {
                boolean ok = kfc.udp.core.signaling.MojangAuth.ensureToken() != null
                        || kfc.udp.core.signaling.MojangAuth.lastError() == null; // null = 서버가 인증을 안 씀
                client.execute(() -> {
                    if (ok) {
                        QuicBridge.publishPublicRoom(code, pubTitle, pubName, pubUuid, 1, pubMax);
                    } else {
                        String why = kfc.udp.core.signaling.MojangAuth.lastError();
                        kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.public_auth_failed",
                                why != null ? why : "?"));
                    }
                });
            }, "instant-p2p-publish-auth");
            authThread.setDaemon(true);
            authThread.start();
        }

        activeInviteCode = code;
        activeGameMode = gameMode;
        activeAllowCheats = allowCheats;
        activePublicRoom = publicRoom;
        activeTitle = title;
        activeChannel = kfc.udp.core.config.P2PConfig.getChannelKey();
        QuicBridge.roomInfoChanged();
        kfcudp$refreshTabList(server);

        // 초대 코드 자체는 채팅에 안 띄운다(화면 공유·방송으로 새지 않게) — 누르면 클립보드로만 복사된다.
        kfcudp$tell(client, kfcudp$inviteMessage(code));
        // 과거 버전이면 알린다 — 서버에 지금 물어보고(UpdateNotifier.gate) 답이 오면 채팅·토스트로.
        kfc.udp.client.update.UpdateNotifier.gate(); // 서버에 지금 물어보고 새 버전이면 채팅·토스트
        if (publicRoom) kfcudp$sendPublicRoomNotice(client, title);
    }

    /**
     * CustomRoomScreen에서 이미 켜진 방을 "적용" 누를 때 호출 — startCustomRoom과 달리
     * 새 초대 코드를 발급하거나 방을 닫았다 다시 열지 않는다. gameMode/maxPlayers/
     * allowCheats는 openRoomNow가 "바닐라 Open to LAN으로 이미 열려 있는 경우" 쓰는
     * 것과 똑같은 값-갱신 경로를 그대로 재사용한다 — 핫스왑 중인 방도 결국 그 상태와
     * 동일(이미 열려 있음)하기 때문. publicRoom/제목은 같은 코드에 새로 태그만 다시
     * 걸도록 일단 내렸다 필요하면 다시 올린다(unpublish 후 publish) — on/off 전환과
     * 제목 변경 둘 다 이 순서 하나로 처리된다.
     */
    //? if >=26.1 {
    /*public static boolean applyRoomSettings(Minecraft client,
                                       GameType gameMode, int maxPlayers, boolean allowCheats,
                                       boolean publicRoom, String title, boolean allowBroadcast) {
        if (activeInviteCode == null || client.player == null) return false;
        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) return false;

        int oldMaxPlayers = activeMaxPlayers;
        activeMaxPlayers = maxPlayers;
        BanList.setRoomMaxPlayers(maxPlayers);

        // 26.2+는 kfcudp$applyGuestCommandAccess가 setGuestCommandAccess/setCommandsAllowedForOtherPlayers를
        // 부르는데, 그게 IntegratedServerMaxPlayersMixin의 동기화 훅(kfcudp$syncGuestCheats)을 건드려서
        // activeAllowCheats가 이 호출 도중에 이미 새 값으로 바뀐다 — 아래 "바뀐 설정" 비교보다 먼저
        // 비교값을 떠 둬야 "치트 허용 로그가 안 뜬다" 버그가 안 생긴다.
        boolean allowCheatsChanged = allowCheats != activeAllowCheats;
        kfcudp$applyGuestCommandAccess(server, allowCheats);
        kfcudp$setGuestGameMode(server, gameMode);

        boolean allowBroadcastChanged = allowBroadcast != kfc.udp.core.config.P2PConfig.isAllowBroadcast();
        kfc.udp.core.config.P2PConfig.setAllowBroadcast(allowBroadcast);

        server.execute(() -> server.execute(() -> {
            P2PBanManager.reregisterToDispatcher(server);
            P2PWhitelistManager.reregisterToDispatcher(server);
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                // 명령어 트리만 보내면 클라이언트가 아는 권한 레벨(게임 모드 전환기 등)은 옛 값으로 남는다 —
                // /op 와 같은 경로로 레벨과 트리를 같이 보낸다.
                server.getPlayerList().sendPlayerPermissionLevel(sp);
                // forcedGameMode는 새로 들어오는 접속자에게만 적용되므로, 이미 접속
                // 중인 게스트는 따로 즉시 바꿔줘야 한다. 방장 본인은 건드리지 않는다
                // (호스트는 자기 세이브의 원래 게임모드를 그대로 유지).
                // 관전 대기 중인 사람은 건드리지 않는다(허용할 때 방 모드가 된다) — 안 그러면 설정을 적용하는 순간 대기자가 관전에서 풀린다
                if (!P2PBanManager.isHost(server, sp) && !kfc.udp.core.moderation.AdmitList.isPending(P2PBanManager.profileId(sp.getGameProfile()))) {
                    sp.setGameMode(gameMode);
                }
            }
            // 방 상태(정원·방송 허용)가 바뀌면 접속자에게 다시 내려보낸다 — 이게 없으면 ESC 화면
            // 인원 표시와 방송인의 강퇴 버튼 표시가 재접속해야만 맞춰진다.
            if (maxPlayers != oldMaxPlayers || allowBroadcastChanged) {
                kfc.udp.client.room.RoomRoles.broadcast(server);
            }
        }));

        // 관련 없는 옵션(치트/관리 명령어)이 바뀔 때마다 공개 목록을 매번 내렸다
        // 다시 올리면 목록에서 방이 깜빡이고 시그널링에도 괜한 부하가 간다 —
        // 공개 여부/제목/정원이 실제로 달라질 때만 unpublish/publish한다. 정원은
        // (제목과 마찬가지로) 자기 전용 "적용" 버튼을 눌러야만 여기로 들어오므로
        // 스팸 걱정 없이 디바운스 없이 바로 반영한다 — 예전엔 인원 변경과 같은
        // 디바운스(최대 5초) 경로를 타서 제목은 즉시 바뀌는데 정원만 늦게(또는
        // 그 사이 또 바뀌면 아예 안) 반영되는 것처럼 보였다.
        title = titleOrDefault(publicRoom, title, client.player.getName().getString());
        // 채널도 제목/정원과 마찬가지로 "적용" 버튼 전용 경로로만 여기 들어오므로
        // 스팸 걱정 없이 바로 반영한다 — 예전엔 채널만 바뀐 경우를 안 쳐서, 초대 코드를
        // 재생성(방 재시작)해야만 새 채널이 실제 공지에 반영되는 것처럼 보였다.
        String channel = kfc.udp.core.config.P2PConfig.getChannelKey();
        boolean publicChanged = announceChanged(publicRoom, title, maxPlayers, channel, allowBroadcastChanged, oldMaxPlayers);
        if (publicChanged) {
            if (publicRoom) {
                // publishPublicRoom(=PublicRoomAnnouncer.publish)이 방 코드·채널이 그대로면 재접속 없이
                // 메시지만 보낸다 — 여기서 먼저 내릴 필요가 없다(제목·정원만 바뀐 흔한 경우가 이렇게 된다).
                // 여기서도 activeGuestCount를 쓴다 — 필드 선언부 주석 참고: GUI 스레드에서
                // 서버 스레드가 만지는 플레이어 목록을 직접 스냅샷하는 건 안전하지 않다.
                QuicBridge.publishPublicRoom(activeInviteCode, title, client.player.getName().getString(),
                        client.player.getUUID().toString(), activeGuestCount + 1, maxPlayers);
                // 공개를 새로 켰을 때 방장에게 목록에 뭐로 보이는지 알린다 — 제목 변경은 아래에서 방 전원에게 알린다.
                if (!activePublicRoom) kfcudp$sendPublicRoomNotice(client, title);
            } else {
                QuicBridge.unpublishPublicRoom();
            }
        }

        // 바뀐 방 설정을 방 전원(방장 포함)에게 채팅으로 알린다. 채널·중계 강제는 방장 개인 설정이라 빼고(채널은
        // 가리기 기능이 있을 만큼 드러나면 안 되는 값), 제목은 따로 한 줄. 보내는 건 서버 스레드에서.
        java.util.List<Component> changes = new java.util.ArrayList<>();
        if (gameMode != activeGameMode) {
            changes.add(Component.translatable("instant-p2p.msg.setting.game_mode", gameMode.getShortDisplayName()));
        }
        if (maxPlayers != oldMaxPlayers) {
            changes.add(Component.translatable("instant-p2p.msg.setting.max_players", maxPlayers));
        }
        if (allowCheatsChanged) {
            changes.add(Component.translatable("instant-p2p.msg.setting.allow_commands",
                    Component.translatable(allowCheats ? "options.on" : "options.off")));
        }
        if (publicRoom != activePublicRoom) {
            changes.add(Component.translatable("instant-p2p.msg.setting.public",
                    Component.translatable(publicRoom ? "options.on" : "options.off")));
        }
        if (allowBroadcastChanged) {
            changes.add(Component.translatable("instant-p2p.msg.setting.allow_broadcast",
                    Component.translatable(allowBroadcast ? "options.on" : "options.off")));
        }
        // 제목은 방을 새로 공개할 때도 알린다 — 공개하는 순간이 곧 목록에 그 제목이 처음 걸리는 때라서.
        boolean titleChanged = publicRoom && (!activePublicRoom || !title.equals(activeTitle));
        MutableComponent joined = Component.empty();
        for (int i = 0; i < changes.size(); i++) {
            if (i > 0) joined.append(", ");
            joined.append(changes.get(i));
        }
        Component settingsMsg = changes.isEmpty() ? null : Component.translatable("instant-p2p.msg.room_settings_changed", joined);
        Component titleMsg = titleChanged ? Component.translatable("instant-p2p.msg.room_title_changed",
                Component.literal(title).withStyle(ChatFormatting.RESET)) : null;
        if (settingsMsg != null || titleMsg != null) {
            server.execute(() -> {
                if (settingsMsg != null) server.getPlayerList().broadcastSystemMessage(settingsMsg, false);
                if (titleMsg != null) server.getPlayerList().broadcastSystemMessage(titleMsg, false);
            });
        }

        activeGameMode = gameMode;
        activeAllowCheats = allowCheats;
        activePublicRoom = publicRoom;
        activeTitle = title;
        activeChannel = channel;
        QuicBridge.roomInfoChanged();
        return settingsMsg != null || titleMsg != null;
    }

    *///?} else {
    public static boolean applyRoomSettings(MinecraftClient client,
                                       GameMode gameMode, int maxPlayers, boolean allowCheats,
                                       boolean publicRoom, String title, boolean allowBroadcast) {
        if (activeInviteCode == null || client.player == null) return false;
        IntegratedServer server = client.getServer();
        if (server == null) return false;

        int oldMaxPlayers = activeMaxPlayers;
        activeMaxPlayers = maxPlayers;
        BanList.setRoomMaxPlayers(maxPlayers);

        boolean allowBroadcastChanged = allowBroadcast != kfc.udp.core.config.P2PConfig.isAllowBroadcast();
        kfc.udp.core.config.P2PConfig.setAllowBroadcast(allowBroadcast);

        server.getPlayerManager().setCheatsAllowed(allowCheats);
        ((kfc.udp.client.mixin.host.IntegratedServerAccessor) server)
                .kfcudp$setForcedGameMode(gameMode);
        //? if <1.21.9 {
        ((kfc.udp.client.mixin.host.PlayerManagerAccessor) server.getPlayerManager())
                .kfcudp$setMaxPlayers(maxPlayers);
        //?}

        server.execute(() -> server.execute(() -> {
            P2PBanManager.reregisterToDispatcher(server);
            P2PWhitelistManager.reregisterToDispatcher(server);
            for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
                // 명령어 트리만 보내면 클라이언트가 아는 권한 레벨(게임 모드 전환기 등)은 옛 값으로 남는다 —
                // /op 와 같은 경로로 레벨과 트리를 같이 보낸다.
                server.getPlayerManager().sendCommandTree(sp);
                // forcedGameMode는 새로 들어오는 접속자에게만 적용되므로, 이미 접속
                // 중인 게스트는 따로 즉시 바꿔줘야 한다. 방장 본인은 건드리지 않는다
                // (호스트는 자기 세이브의 원래 게임모드를 그대로 유지).
                // 관전 대기 중인 사람은 건드리지 않는다(허용할 때 방 모드가 된다) — 안 그러면 설정을 적용하는 순간 대기자가 관전에서 풀린다
                if (!P2PBanManager.isHost(server, sp) && !kfc.udp.core.moderation.AdmitList.isPending(P2PBanManager.profileId(sp.getGameProfile()))) {
                    sp.changeGameMode(gameMode);
                }
            }
            // 방 상태(정원·방송 허용)가 바뀌면 접속자에게 다시 내려보낸다 — 이게 없으면 ESC 화면
            // 인원 표시와 방송인의 강퇴 버튼 표시가 재접속해야만 맞춰진다.
            if (maxPlayers != oldMaxPlayers || allowBroadcastChanged) {
                kfc.udp.client.room.RoomRoles.broadcast(server);
            }
        }));

        // 관련 없는 옵션(치트/관리 명령어)이 바뀔 때마다 공개 목록을 매번 내렸다
        // 다시 올리면 목록에서 방이 깜빡이고 시그널링에도 괜한 부하가 간다 —
        // 공개 여부/제목/정원이 실제로 달라질 때만 unpublish/publish한다. 정원은
        // (제목과 마찬가지로) 자기 전용 "적용" 버튼을 눌러야만 여기로 들어오므로
        // 스팸 걱정 없이 디바운스 없이 바로 반영한다 — 예전엔 인원 변경과 같은
        // 디바운스(최대 5초) 경로를 타서 제목은 즉시 바뀌는데 정원만 늦게(또는
        // 그 사이 또 바뀌면 아예 안) 반영되는 것처럼 보였다.
        title = titleOrDefault(publicRoom, title, client.player.getName().getString());
        // 채널도 제목/정원과 마찬가지로 "적용" 버튼 전용 경로로만 여기 들어오므로
        // 스팸 걱정 없이 바로 반영한다 — 예전엔 채널만 바뀐 경우를 안 쳐서, 초대 코드를
        // 재생성(방 재시작)해야만 새 채널이 실제 공지에 반영되는 것처럼 보였다.
        String channel = kfc.udp.core.config.P2PConfig.getChannelKey();
        boolean publicChanged = announceChanged(publicRoom, title, maxPlayers, channel, allowBroadcastChanged, oldMaxPlayers);
        if (publicChanged) {
            if (publicRoom) {
                // publishPublicRoom(=PublicRoomAnnouncer.publish)이 방 코드·채널이 그대로면 재접속 없이
                // 메시지만 보낸다 — 여기서 먼저 내릴 필요가 없다(제목·정원만 바뀐 흔한 경우가 이렇게 된다).
                // 여기서도 activeGuestCount를 쓴다 — 필드 선언부 주석 참고: GUI 스레드에서
                // 서버 스레드가 만지는 플레이어 목록을 직접 스냅샷하는 건 안전하지 않다.
                QuicBridge.publishPublicRoom(activeInviteCode, title, client.player.getName().getString(),
                        client.player.getUuid().toString(), activeGuestCount + 1, maxPlayers);
                // 공개를 새로 켰을 때 방장에게 목록에 뭐로 보이는지 알린다 — 제목 변경은 아래에서 방 전원에게 알린다.
                if (!activePublicRoom) kfcudp$sendPublicRoomNotice(client, title);
            } else {
                QuicBridge.unpublishPublicRoom();
            }
        }

        // 바뀐 방 설정을 방 전원(방장 포함)에게 채팅으로 알린다. 채널·중계 강제는 방장 개인 설정이라 빼고(채널은
        // 가리기 기능이 있을 만큼 드러나면 안 되는 값), 제목은 따로 한 줄. 보내는 건 서버 스레드에서.
        java.util.List<Text> changes = new java.util.ArrayList<>();
        if (gameMode != activeGameMode) {
            changes.add(Text.translatable("instant-p2p.msg.setting.game_mode", gameMode.getSimpleTranslatableName()));
        }
        if (maxPlayers != oldMaxPlayers) {
            changes.add(Text.translatable("instant-p2p.msg.setting.max_players", maxPlayers));
        }
        if (allowCheats != activeAllowCheats) {
            changes.add(Text.translatable("instant-p2p.msg.setting.allow_commands",
                    Text.translatable(allowCheats ? "options.on" : "options.off")));
        }
        if (publicRoom != activePublicRoom) {
            changes.add(Text.translatable("instant-p2p.msg.setting.public",
                    Text.translatable(publicRoom ? "options.on" : "options.off")));
        }
        if (allowBroadcastChanged) {
            changes.add(Text.translatable("instant-p2p.msg.setting.allow_broadcast",
                    Text.translatable(allowBroadcast ? "options.on" : "options.off")));
        }
        // 제목은 방을 새로 공개할 때도 알린다 — 공개하는 순간이 곧 목록에 그 제목이 처음 걸리는 때라서.
        boolean titleChanged = publicRoom && (!activePublicRoom || !title.equals(activeTitle));
        MutableText joined = Text.empty();
        for (int i = 0; i < changes.size(); i++) {
            if (i > 0) joined.append(", ");
            joined.append(changes.get(i));
        }
        Text settingsMsg = changes.isEmpty() ? null : Text.translatable("instant-p2p.msg.room_settings_changed", joined);
        Text titleMsg = titleChanged ? Text.translatable("instant-p2p.msg.room_title_changed",
                Text.literal(title).formatted(Formatting.RESET)) : null;
        if (settingsMsg != null || titleMsg != null) {
            server.execute(() -> {
                if (settingsMsg != null) server.getPlayerManager().broadcast(settingsMsg, false);
                if (titleMsg != null) server.getPlayerManager().broadcast(titleMsg, false);
            });
        }

        activeGameMode = gameMode;
        activeAllowCheats = allowCheats;
        activePublicRoom = publicRoom;
        activeTitle = title;
        activeChannel = channel;
        QuicBridge.roomInfoChanged();
        return settingsMsg != null || titleMsg != null;
    }

    //?}

    // title을 그냥 %s로 넣으면 원문 앞쪽 §7(회색) 서식이 그대로 이어져서 제목까지 회색으로
    // 물든다 — 명시적으로 RESET을 줘서 끊어준다. 닫는 괄호는 제목 뒤라 서식이 끊겨 있으므로
    // 원문에서 §7을 다시 줘야 회색이 된다.
    //? if >=26.1 {
    /*private static void kfcudp$sendPublicRoomNotice(Minecraft client, String title) {
        client.player.sendSystemMessage(Component.translatable("instant-p2p.msg.public_room_notice",
                Component.literal(title).withStyle(ChatFormatting.RESET)));
    }
    *///?} else {
    private static void kfcudp$sendPublicRoomNotice(MinecraftClient client, String title) {
        client.player.sendMessage(Text.translatable("instant-p2p.msg.public_room_notice",
                Text.literal(title).formatted(Formatting.RESET)), false);
    }
    //?}

    public static void cancelInvite() {
        cancelInvite(null, false);
    }
    /**
     * 일시정지 화면(ESC)의 "방 닫기"(확인 화면에서 예) — 방을 완전히 닫고 알린 뒤 곧장 게임 화면으로 돌아간다
     * (초대코드 재생성·설정 적용과 같은 흐름). 다음에 ESC를 열면 새 일시정지 화면이라 버튼도 새로 그려진다.
     * <p>
     * kickBlockedPlayer: 방장이 "플레이어 차단"(BlockedPlayersScreen 접속자 모드)으로 차단하면 지금 방에 있는
     * 그 사람도 바로 내보낸다 — 밴 목록엔 이미 들어가 있어 다시 들어오려 해도 로그인 단계에서 막힌다.
     * 방장이 아니면(접속자끼리 차단) 아무 것도 안 한다.
     */
    /** 방 닫기 확인 — 한 번 누르면 접속자가 전부 끊기니 바닐라 확인 화면을 거친다. 취소하면 backTo 로 돌아온다(방 설정 변경 화면 등). */
    //? if >=26.1 {
    /*public static void confirmCloseRoom(net.minecraft.client.gui.screens.Screen backTo) {
        var client = kfcudp$client();
        client.setScreenAndShow(new net.minecraft.client.gui.screens.ConfirmScreen(
                yes -> {
                    if (yes) closeRoomFromMenu();
                    else client.setScreenAndShow(backTo);
                },
                Component.translatable("instant-p2p.pause.close_room_confirm.title"),
                Component.translatable("instant-p2p.pause.close_room_confirm.message"),
                Component.translatable("instant-p2p.pause.close_room"),
                net.minecraft.network.chat.CommonComponents.GUI_CANCEL));
    }
    *///?} else {
    public static void confirmCloseRoom(Screen backTo) {
        var client = kfcudp$client();
        client.setScreen(new net.minecraft.client.gui.screen.ConfirmScreen(
                yes -> {
                    if (yes) closeRoomFromMenu();
                    else client.setScreen(backTo);
                },
                Text.translatable("instant-p2p.pause.close_room_confirm.title"),
                Text.translatable("instant-p2p.pause.close_room_confirm.message"),
                Text.translatable("instant-p2p.pause.close_room"),
                net.minecraft.screen.ScreenTexts.CANCEL));
    }
    //?}

    public static void closeRoomFromMenu() {
        var client = kfcudp$client();
        closeRoomCompletely(client);
        kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.room_closed"));
        kfcudp$closeScreenAndGrab(client);
    }

    public static void kickBlockedPlayer(String uuid) {
        IntegratedServer server = kfcudp$hostServer(kfcudp$client());
        if (server == null || activeInviteCode == null) return;
        java.util.UUID id = java.util.UUID.fromString(uuid);
        server.execute(() -> kfcudp$disconnectByUuid(server, id, "instant-p2p.msg.kicked_blocked"));
    }

    // "Open to LAN" 상태(isRemote/isPublished)와 LanServerPinger 브로드캐스트를
    // 정리한다 — closeRoomCompletely가 부른다. closeRoomCompletely 자기 자신의
    // Mojang/Yarn 분기 "안"에다 26.2/26.1/Yarn 3단 분기를 또 넣으면(예전에
    // 시도해봤다가 컴파일이 통째로 깨졌다) 바깥 Mojang 주석 블록(/* ... */) 안에서
    // 안쪽 분기가 쓰는 또 다른 /* ... */가 Java는 블록 주석을 중첩 못 해서 바깥
    // 주석을 도중에 끊어버린다 — 그래서 이 3단 분기는 따로 최상위 메서드로 뺐다.
    //? if >=26.2 {
    /*private static void closeLanServer(IntegratedServer server) {
        // 26.2는 이 전체(pinger 정지+null화, 포트 -1, MultiplayerScope.OFF, 명령어
        // 권한 재동기화)를 처리하는 teardownPublishedState()가 바닐라에 있다.
        ((kfc.udp.client.mixin.host.IntegratedServerAccessor) server).kfcudp$teardownPublishedState();
    }
    *///?} else {
    //? if >=26.1 <26.2 {
    /*private static void closeLanServer(IntegratedServer server) {
        kfc.udp.client.mixin.host.IntegratedServerAccessor accessor =
                (kfc.udp.client.mixin.host.IntegratedServerAccessor) server;
        net.minecraft.client.server.LanServerPinger pinger = accessor.kfcudp$getLanPinger();
        if (pinger != null) pinger.interrupt();
        accessor.kfcudp$setLanPinger(null);
        accessor.kfcudp$setLanPort(-1);
    }
    *///?} else {
    private static void closeLanServer(IntegratedServer server) {
        kfc.udp.client.mixin.host.IntegratedServerAccessor accessor =
                (kfc.udp.client.mixin.host.IntegratedServerAccessor) server;
        net.minecraft.client.network.LanServerPinger pinger = accessor.kfcudp$getLanPinger();
        if (pinger != null) pinger.interrupt();
        accessor.kfcudp$setLanPinger(null);
        accessor.kfcudp$setLanPort(-1);
    }
    //?}
    //?}

    /** 방을 완전히 닫는다(일시정지 화면의 "방 닫기" 버튼) — 게스트를 내보내고
     * 시그널링 등록(로비/공개 목록)을 제거하는 것(cancelInvite가 이미 처리)에
     * 더해, 랜 서버 자체도 완전히 닫는다: 리스닝 채널을 닫아 새 접속을 막고,
     * "Open to LAN" 상태(isRemote/isPublished)를 리셋하고, 로컬망에 존재를
     * 계속 알리는 LanServerPinger 브로드캐스트도 멈춘다(세 개 다 따로 처리해야
     * 하는 이유는 IntegratedServerAccessor 클래스 주석 참고) — 그냥 두면 우리
     * 초대코드 경로 말고도 같은 네트워크의 다른 사람이 바닐라 LAN 목록/직접
     * 접속으로 여전히 들어올 수 있기 때문이다. 방 옵션은 전부 기본값으로
     * 되돌리되, 중계 통신 강제는 방 옵션이 아니라 전역 클라이언트 설정이라
     * 그대로 둔다(Config 값 유지). 월드 자체는 안 건드리므로 싱글플레이는
     * 그대로 이어간다. */
    //? if >=26.1 {
    /*public static void closeRoomCompletely(Minecraft client) {
    *///?} else {
    public static void closeRoomCompletely(MinecraftClient client) {
    //?}
        if (activeInviteCode == null) return;
        IntegratedServer server = kfcudp$hostServer(client);
        cancelInvite();
        if (server != null) {
            server.execute(() -> {
                // ServerNetworkIo/ServerConnectionListener#stop()은 아직 접속 중인 연결(호스트
                // 포함)엔 손대지 않고 "새 연결을 받는" 리스닝 채널만 닫는다(바이트코드로 확인).
                kfcudp$stopListening(server);
                // 위 stop()은 "Open to LAN" 상태 자체나 로컬망 브로드캐스트는 안
                // 건드린다 — closeLanServer/IntegratedServerAccessor 클래스 주석 참고.
                closeLanServer(server);
            });
        }
        activeGameMode = kfcudp$defaultGameMode();
        resetOptions();
    }

    public static void cancelInvite(IntegratedServer explicitServer, boolean waitForClose) {
        activeInviteCode = null;
        activeGuestCount = 0;
        BanList.setRoomMaxPlayers(0);
        // 공개 목록에선 곧장 내린다 — 아래 1.5초 지연은 기존 터널로 Disconnect 패킷이 빠져나갈
        // 시간일 뿐인데, 예전엔 목록 제거까지 같이 늦어져서 그 사이 LAN이 이미 닫힌 방을
        // 누군가 눌러 접속에 실패했다.
        QuicBridge.unpublishPublicRoom();
        closeRoomGracefully(explicitServer, waitForClose);
    }

    // ServerDisconnectStopMixin(서버 스레드, 안전망)이 호출한다. Mixin이 들고 있는
    // 서버 인스턴스를 그대로 받는다(통합 서버를 다시 조회하면 이미 null로 비워진 뒤일 수 있다).
    public static void kfcudp$onWorldStopping(IntegratedServer explicitServer) {
        openingAttempt = null; // 여는 중이던 방은 버린다
        if (activeInviteCode != null) cancelInvite(explicitServer, false);
    }

    // IntegratedServerStopMixin(stop/halt HEAD)이 호출한다 — 실제로 방을 정리하는
    // 건 거의 항상 이쪽이고, 이 지점은 렌더 스레드다. 그대로 블로킹해서 기다리면
    // "Saving level" 화면을 그릴 기회조차 없이 그 프레임에 멈춘 것처럼 보인다
    // (렌더 루프 자체가 우리 sleep 안에 갇히므로) — 블로킹 전에 그 화면을 먼저
    // 강제로 한 프레임 그려서 바닐라가 종료할 때와 똑같이 보이게 한다.
    public static void kfcudp$onIntegratedServerStopping(IntegratedServer explicitServer) {
        openingAttempt = null; // 여는 중이던 방은 버린다
        if (activeInviteCode == null) return;
        kfcudp$showSavingLevelScreen();
        cancelInvite(explicitServer, true);
    }

    /**
     * 게스트를 먼저 정상적인 사유로 끊고(0x1B Disconnect), 그 패킷이 터널을
     * 통과할 시간을 준 뒤에야 실제로 터널(QuicHost)을 종료한다.
     * <p>
     * 터널을 바로 끊어버리면 조인자 쪽 Minecraft 클라이언트는 소켓이 그냥
     * 뚝 끊긴 걸로 보여서 "Internal Exception: connection reset" 같은 날것의
     * 에러 화면이 뜬다 — 정상 Disconnect 패킷이 먼저 지나가야 "방장이 방을
     * 닫았습니다" 같은 깔끔한 화면이 뜬다.
     * <p>
     * {@code explicitServer}가 있으면(월드 종료 경로) 그걸 그대로 쓰고, 없으면(방
     * 재생성 경로, null) {@code client}에서 새로 조회한다. {@code waitForClose}는
     * kfcudp$onIntegratedServerStopping이 "Saving level" 화면을 이미 그린 뒤에만
     * true로 넘어온다 — 그 전에는 절대 렌더 스레드를 블로킹하면 안 된다.
     */
    public static void closeRoomGracefully(IntegratedServer explicitServer, boolean waitForClose) {
        boolean[] hadGuests = {false};
        try {
            IntegratedServer server = explicitServer != null ? explicitServer : kfcudp$hostServer(kfcudp$client());
            if (server != null) {
                final IntegratedServer finalServer = server;
                // execute()는 큐잉만 하고 안 기다리는데, SERVER_STOPPING/onDisconnected 경로는 이미
                // 서버 스레드 안이라 그러면 서버가 틱 루프를 멈춘 뒤라 영영 실행 안 될 수 있다.
                // kfcudp$submitAndJoin은 이미 서버 스레드면 즉시 실행하고, 아니면(방 재생성,
                // 클라이언트 스레드) 큐잉 후 완료까지 기다린다. Yarn의 executeSync()는 이름과 달리
                // 그냥 execute()의 별칭이라 안 기다린다(바이트코드 확인) — submitAndJoin이어야 한다.
                kfcudp$submitAndJoin(finalServer, () -> {
                    try {
                        kfc.udp.client.moderation.AdmitGate.reset(finalServer); // 관전 대기자의 게임 모드를 되돌린다 — 연결을 끊기 전에(끊기면 관전 모드가 저장된다)
                        hadGuests[0] = kfcudp$playerCount(finalServer) > 1;
                        kfcudp$disconnectGuests(finalServer, "instant-p2p.msg.room_closed");
                        kfc.udp.client.moderation.P2POpManager.revokeFromServer(finalServer); // 이번 방에서 올린 OP 만 월드 OP 목록에서 내린다
                    } catch (Exception e) {
                        LOG.warn("[instant-p2p] Failed to kick guests before closing room: {}", e.getMessage());
                    }
                });
            }
        } catch (Exception e) {
            LOG.warn("[instant-p2p] closeRoomGracefully failed: {}", e.getMessage());
        }
        kfcudp$delayedStopHost(waitForClose && hadGuests[0], waitForClose);
    }

    // 연달아 새 방을 열면 startCustomRoom → QuicBridge.startHost가 이미 이전
    // 인스턴스를 동기적으로 닫아 둔다 — 그 사이 새 방이 열리지 않았을 때만(토큰이
    // 여전히 현재 호스트일 때만) 실제로 멈춘다. waitForClose면("Saving level" 화면을
    // 이미 그려 둔 월드 종료 경로) 이 지연 자체가 호출자를 블로킹하고, 아니면(방
    // 재생성) 별도 스레드로 흘려보내 게임을 안 멈추게 한다.
    private static void kfcudp$delayedStopHost(boolean flush, boolean waitForClose) {
        Object hostToken = QuicBridge.currentHostToken();
        if (waitForClose) {
            // 끊는 패킷을 받을 접속자가 없으면 기다리지 않는다
            if (flush) try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            QuicBridge.stopHostIfCurrent(hostToken);
            return;
        }
        Thread t = new Thread(() -> {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            QuicBridge.stopHostIfCurrent(hostToken);
        }, "kfcudp-room-close");
        t.setDaemon(true);
        t.start();
    }
}
