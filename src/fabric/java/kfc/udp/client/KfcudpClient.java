package kfc.udp.client;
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

import java.util.Random;

public class KfcudpClient implements ClientModInitializer {

    public static final Logger LOG = LoggerFactory.getLogger("instant-p2p");
    private static final Random RANDOM = new Random();
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static String activeInviteCode = null;
    private static int activeMaxPlayers = 8;
    /** 지금 접속해 있는 게스트 수(방장 제외) — 공개 방 목록의 인원 표기용으로 JOIN/
     * DISCONNECT 리스너에서 직접 증감시켜 둔다. <b>등급(개발자·서포터·방송인)과 무관하게
     * 전부 센다</b> — P2PBanManager.countedPlayers(정원 게이트)와 ESC 인원 표기가 이미 전원을
     * 세므로 여기만 특혜자를 빼면 목록엔 자리가 남아 보이는데 눌러도 "방이 꽉 찼습니다"가 뜬다.
     * 정원을 무시하고 들어가는 건 특혜를 가진 본인뿐이고(checkCanJoin의 !hasPerk), 들어간 뒤엔
     * 그 사람도 한 자리를 실제로 차지한다. {@code server.getPlayerList().size()}를
     * 그 자리에서 스냅샷하지 않는 이유: (1) DISCONNECT 이벤트가 실제 플레이어 목록
     * 제거보다 먼저/나중에 발생하는지가 마인크래프트 버전/이벤트마다 보장되지 않아
     * 방금 나간 사람이 카운트에 남거나 빠지는 게 일관되지 않았고, (2) applyRoomSettings는
     * 클라이언트(GUI) 스레드에서 곧장 호출되는데 그 안에서 서버 스레드가 언제든 수정할
     * 수 있는 리스트를 직접 읽는 건 스레드 안전하지 않다 — 정수 하나를 증감시키는 게
     * 훨씬 안전하고 정확하다. */
    private static volatile int activeGuestCount = 0;

    // ── 현재 활성 방의 옵션 값(핫스왑용) ─────────────────────────────────────────
    // CustomRoomScreen을 "방 만들기"뿐 아니라 "이미 켜진 방의 설정 변경"에도
    // 재사용하려면, 화면을 다시 열었을 때 지금 실제로 적용돼 있는 값을 채워 넣어야
    // 한다 — applyRoomSettings()/openRoomNow()가 방을 열거나 설정을 바꿀 때마다
    // 여기 같이 기록해 둔다. isRoomActive()가 false면(방이 없음) 의미 없는 값.
    private static boolean activeAllowCheats = false;
    private static boolean activePublicRoom = false;
    private static String activeTitle = "";
    /** 마지막으로 실제 공지(announce)에 실려나간 채널값 — applyRoomSettings가 채널만
     * 바뀌었을 때도(제목/정원/공개여부는 그대로여도) 재공지가 필요한지 판단하는 데 쓴다. */
    private static String activeChannel = "";
    //? if >=26.1 {
    /*private static GameType activeGameMode = GameType.ADVENTURE;
    *///?} else {
    private static GameMode activeGameMode = GameMode.ADVENTURE;
    //?}

    public static boolean isRoomActive() { return activeInviteCode != null; }
    /** 개발 자동 시험(DevAuto) 전용 — 지금 열린 방의 초대 코드(없으면 null). */
    public static String devInviteCode() { return activeInviteCode; }

    /** 내가 열어 둔 방 코드 — 방 목록이 "내 방은 절대 숨기지 않게" 쓴다. 없으면 null. */
    public static String activeRoomCode() { return activeInviteCode; }

    /** 지금 이 클라이언트가 아는 방장 UUID — 내가 방장이면 내 UUID, 접속자면 JOIN 때 받아둔
     * {@link #guestHostUuid}(둘 다 아니면 null). DevBadge의 방장 표시(📶)가 이걸로 판단한다. */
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
    public static int getActiveMaxPlayers() { return activeMaxPlayers; }
    public static boolean isActiveAllowCheats() { return activeAllowCheats; }
    public static boolean isActivePublicRoom() { return activePublicRoom; }
    public static String getActiveTitle() { return activeTitle; }

    /** 서버의 호스트 로그에 보낼 방 설정(JSON). 방이 안 열려 있으면 "". 제목은 공개 방일 때만 싣는다. */
    public static String roomInfoJson() {
        if (activeInviteCode == null) return "";
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("public", activePublicRoom);
        o.addProperty("title", activePublicRoom && activeTitle != null ? activeTitle : "");
        o.addProperty("max", activeMaxPlayers);
        com.google.gson.JsonObject opts = new com.google.gson.JsonObject();
        if (activeGameMode != null) opts.addProperty("mode", activeGameMode.name().toLowerCase(java.util.Locale.ROOT));
        opts.addProperty("cheats", activeAllowCheats);
        opts.addProperty("broadcast", kfc.udp.core.config.P2PConfig.isAllowBroadcast());
        opts.addProperty("relay_forced", kfc.udp.core.config.P2PConfig.isRelayOnly());
        opts.addProperty("signed", isSignedChatEnforced()); // 서버가 이 값이 거짓인 방을 공개 목록에서 뺀다
        o.add("opts", opts);
        return o.toString();
    }
    //? if >=26.1 {
    /*public static GameType getActiveGameMode() { return activeGameMode; }
    public static boolean isSignedChatEnforced() {
        net.minecraft.server.MinecraftServer srv = Minecraft.getInstance().getSingleplayerServer();
        return srv != null && srv.enforceSecureProfile();
    }
    public static void onSignalingState(boolean up, String reason) {
        Minecraft c = Minecraft.getInstance();
        if (!up && reason != null && reason.startsWith("reject:")) { // 서버가 알려 준 사유(제재 등)를 이유와 함께 보여 준다
            String[] p = reason.split(":");
            String text = kfc.udp.core.Reject.message("reject=" + p[1] + (p.length > 2 ? " until=" + p[2] : ""));
            if (text != null) { c.execute(() -> kfcudp$tell(c, Component.literal(text))); return; }
        }
        String key = up ? "instant-p2p.msg.signaling_recovered"
                : "426".equals(reason) ? "instant-p2p.msg.host_outdated"
                : "403".equals(reason) ? "instant-p2p.msg.host_restricted"
                : "401".equals(reason) ? "instant-p2p.msg.host_need_premium"
                : "instant-p2p.msg.signaling_unreachable";
        c.execute(() -> kfcudp$tell(c, Component.translatable(key)));
    }
    // 서버가 방 제목을 걸러냈다 — 목록에 옛 제목이 남아 보이지 않게 공개를 끈다(제목을 고쳐 다시 켜면 된다).
    private static void forcePublicOff() {
        if (!activePublicRoom) return;
        QuicBridge.unpublishPublicRoom();
        activePublicRoom = false;
        QuicBridge.roomInfoChanged();
    }
    // 방 입장 대기(QuicClient.connectWaitingForRoom) — 접속 화면의 상태 글자를 "입장 대기 n/최대"로 바꾸고, 끝나면(0) 바닐라의 "연결 중"으로 되돌린다.
    public static void onRoomBusyWait(int wait, int max) {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> {
            if (!(kfcudp$currentScreen(c) instanceof net.minecraft.client.gui.screens.ConnectScreen screen)) return;
            ((kfc.udp.client.mixin.routing.ConnectScreenAccessor) screen).kfcudp$setStatus(wait > 0
                    ? Component.translatable("instant-p2p.join_room.busy_wait", wait, max)
                    : Component.translatable("connect.connecting"));
        });
    }
    public static void onFloodDefense(boolean on) {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> kfcudp$tell(c, Component.translatable(on ? "instant-p2p.msg.flood_on" : "instant-p2p.msg.flood_off")));
    }
    public static void onServerNotice(String notice) {
        Minecraft c = Minecraft.getInstance();
        if ("unsigned".equals(notice)) c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.unsigned_unlisted")));
        if ("title".equals(notice)) c.execute(() -> { forcePublicOff(); kfcudp$tell(c, Component.translatable("instant-p2p.msg.title_blocked")); });
        if ("quarantine".equals(notice)) c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.room_quarantined")));
        if ("nolog".equals(notice)) c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.room_nolog")));
        if ("update".equals(notice)) kfc.udp.client.update.UpdateNotifier.hint("서버 안내"); // 서버가 재시작됐고 내 모드가 더 낮다 — 서명된 매니페스트를 직접 확인한다
    }

    // 개발 자동 시험(DevAuto) 전용 — 코드로 방에 들어간다.
    public static void devOpenRoomList() { // 방 목록 화면을 바로 연다(DevAuto roomlist) — 화면 모양을 스크린샷으로 볼 때
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> c.setScreenAndShow(new RoomListScreen(kfcudp$currentScreen(c))));
    }

    public static void devJoinRoom(String code) {
        Minecraft c = Minecraft.getInstance();
        joinRoomByCode(c, kfcudp$currentScreen(c), code);
    }

    // 개발 자동 시험(DevAuto) 전용 — 초대 코드 방을 연다.
    public static void devOpenRoom() {
        Minecraft c = Minecraft.getInstance();
        // 개발 계정은 정품 인증을 못 받으니 방의 마크 서버가 인증을 요구하지 않게 한다(접속자도 개발 계정이라 "Invalid session" 으로 거절되던 것) — 개발 환경 전용
        if (c.getSingleplayerServer() != null) { c.getSingleplayerServer().setUsesAuthentication(false); c.getSingleplayerServer().getPlayerList().getPlayers().forEach(p -> p.setGameMode(GameType.CREATIVE)); } // 개발 테스트는 크리에이티브(몹에게 죽지 않게)
        startCustomRoom(c, GameType.CREATIVE, 4, false, Boolean.getBoolean("kfcudp.dev.public"), "dev-test"); // -Dkfcudp.dev.public=true 면 공개 방(공방)으로
    }

    // 구버전 안내를 채팅에 한 번 띄운다(월드 안일 때만 보인다) — UpdateNotifier 가 부른다.
    public static void notifyUpdateChat() {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> {
            var m = kfcudp$outdatedMessage();
            if (m != null) kfcudp$tell(c, m);
        });
    }
    // 방장이 접속자를 다른 서버로 보내려 했다 — TransferBlockMixin 이 막았다.
    public static void onTransferBlocked() {
        Minecraft c = Minecraft.getInstance();
        c.execute(() -> kfcudp$tell(c, Component.translatable("instant-p2p.msg.transfer_blocked")));
    }
    *///?} else {
    public static GameMode getActiveGameMode() { return activeGameMode; }
    public static boolean isSignedChatEnforced() {
        net.minecraft.server.MinecraftServer srv = MinecraftClient.getInstance().getServer();
        return srv != null && srv.shouldEnforceSecureProfile();
    }
    public static void onSignalingState(boolean up, String reason) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (!up && reason != null && reason.startsWith("reject:")) { // 서버가 알려 준 사유(제재 등)를 이유와 함께 보여 준다
            String[] p = reason.split(":");
            String text = kfc.udp.core.Reject.message("reject=" + p[1] + (p.length > 2 ? " until=" + p[2] : ""));
            if (text != null) { c.execute(() -> kfcudp$tell(c, Text.literal(text))); return; }
        }
        String key = up ? "instant-p2p.msg.signaling_recovered"
                : "426".equals(reason) ? "instant-p2p.msg.host_outdated"
                : "403".equals(reason) ? "instant-p2p.msg.host_restricted"
                : "401".equals(reason) ? "instant-p2p.msg.host_need_premium"
                : "instant-p2p.msg.signaling_unreachable";
        c.execute(() -> kfcudp$tell(c, Text.translatable(key)));
    }
    // 서버가 방 제목을 걸러냈다 — 목록에 옛 제목이 남아 보이지 않게 공개를 끈다(제목을 고쳐 다시 켜면 된다).
    private static void forcePublicOff() {
        if (!activePublicRoom) return;
        QuicBridge.unpublishPublicRoom();
        activePublicRoom = false;
        QuicBridge.roomInfoChanged();
    }
    // 방 입장 대기(QuicClient.connectWaitingForRoom) — 접속 화면의 상태 글자를 "입장 대기 n/최대"로 바꾸고, 끝나면(0) 바닐라의 "연결 중"으로 되돌린다.
    public static void onRoomBusyWait(int wait, int max) {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> {
            if (!(kfcudp$currentScreen(c) instanceof net.minecraft.client.gui.screen.multiplayer.ConnectScreen screen)) return;
            ((kfc.udp.client.mixin.routing.ConnectScreenAccessor) screen).kfcudp$setStatus(wait > 0
                    ? Text.translatable("instant-p2p.join_room.busy_wait", wait, max)
                    : Text.translatable("connect.connecting"));
        });
    }
    public static void onFloodDefense(boolean on) {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> kfcudp$tell(c, Text.translatable(on ? "instant-p2p.msg.flood_on" : "instant-p2p.msg.flood_off")));
    }
    public static void onServerNotice(String notice) {
        MinecraftClient c = MinecraftClient.getInstance();
        if ("unsigned".equals(notice)) c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.unsigned_unlisted")));
        if ("title".equals(notice)) c.execute(() -> { forcePublicOff(); kfcudp$tell(c, Text.translatable("instant-p2p.msg.title_blocked")); });
        if ("quarantine".equals(notice)) c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.room_quarantined")));
        if ("nolog".equals(notice)) c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.room_nolog")));
        if ("update".equals(notice)) kfc.udp.client.update.UpdateNotifier.hint("서버 안내"); // 서버가 재시작됐고 내 모드가 더 낮다 — 서명된 매니페스트를 직접 확인한다
    }

    /** 개발 자동 시험(DevAuto) 전용 — 코드로 방에 들어간다. */
    public static void devOpenRoomList() { // 방 목록 화면을 바로 연다(DevAuto roomlist) — 화면 모양을 스크린샷으로 볼 때
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> c.setScreen(new RoomListScreen(c.currentScreen)));
    }

    public static void devJoinRoom(String code) {
        MinecraftClient c = MinecraftClient.getInstance();
        joinRoomByCode(c, kfcudp$currentScreen(c), code);
    }

    /** 개발 자동 시험(DevAuto) 전용 — 초대 코드 방을 연다. */
    public static void devOpenRoom() {
        MinecraftClient c = MinecraftClient.getInstance();
        // 개발 계정은 정품 인증을 못 받으니 방의 마크 서버가 인증을 요구하지 않게 한다(접속자도 개발 계정이라 "Invalid session" 으로 거절되던 것) — 개발 환경 전용
        if (c.getServer() != null) { c.getServer().setOnlineMode(false); c.getServer().getPlayerManager().getPlayerList().forEach(p -> p.changeGameMode(GameMode.CREATIVE)); } // 개발 테스트는 크리에이티브(몹에게 죽지 않게)
        startCustomRoom(c, GameMode.CREATIVE, 4, false, Boolean.getBoolean("kfcudp.dev.public"), "dev-test"); // -Dkfcudp.dev.public=true 면 공개 방(공방)으로
    }

    /** 구버전 안내를 채팅에 한 번 띄운다(월드 안일 때만 보인다) — UpdateNotifier 가 부른다. */
    public static void notifyUpdateChat() {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> {
            var m = kfcudp$outdatedMessage();
            if (m != null) kfcudp$tell(c, m);
        });
    }
    // 방장이 접속자를 다른 서버로 보내려 했다 — TransferBlockMixin 이 막았다.
    public static void onTransferBlocked() {
        MinecraftClient c = MinecraftClient.getInstance();
        c.execute(() -> kfcudp$tell(c, Text.translatable("instant-p2p.msg.transfer_blocked")));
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

    /**
     * 정원(N/M) 표시용 — 접속자는 방장의 {@link #activeMaxPlayers}를 직접 모르므로,
     * 방장이 JOIN 완료 시점에 이 접두사로 시작하는 시스템 메시지로 몰래 보내준다.
     * {@code ClientReceiveMessageEvents.ALLOW_GAME}에서 이 접두사를 가로채 채팅에는
     * 안 띄우고 숫자만 파싱해서 저장한다. 새 커스텀 네트워킹 패킷을 추가하는 대신
     * 이미 쓰고 있는 바닐라 채팅 경로를 재사용 — VILLASframework 시그널링 스키마는
     * 서버가 고정해 둔 거라 건드리지 않는 게 안전하다(QuicHost 클래스 주석 참고).
     */
    /** 접속자 쪽에서 파싱해 캐시해 둔 방 정원. 0이면 아직 못 받음(host이거나, 마커 도착 전). */
    private static volatile int guestRoomMaxPlayers = 0;
    /** 마커로 같이 받은 방장 UUID — 접속자 화면 인원 표시에서 방장은 특혜자여도 세기 위해. */
    private static volatile java.util.UUID guestHostUuid = null;
    /** 마커로 같이 받은 방장의 "방송 허용" 설정 — 접속자는 방장의 P2PConfig를 직접 못 읽는데,
     * 방송인(등급 1)의 강퇴·임시밴 권한이 이 값에 달려 있어서(ExpelManager.handleRequest) 화면이
     * 권한을 실제와 맞게 보여주려면 알아야 한다({@link #isBroadcastAllowedHere}). */
    private static volatile boolean guestAllowBroadcast = false;
    /** 방장이 이 방에 건 스트리머 채널(없으면 "") — 방송인 권한은 방송 허용 + 이 채널이 그 방송인의 채널 이름일 때만 산다. */
    private static volatile String guestStreamerChannel = "";

    /** 방장이 보낸 {@link kfc.udp.client.room.P2PNet.RoomState}를 접속자 쪽에 반영한다 —
     * RoomRoles의 수신 핸들러가 부른다. */
    public static void applyGuestRoomState(int maxPlayers, java.util.UUID hostUuid, boolean allowBroadcast, String streamerChannel) {
        guestRoomMaxPlayers = maxPlayers;
        guestHostUuid = hostUuid;
        guestAllowBroadcast = allowBroadcast;
        guestStreamerChannel = streamerChannel == null ? "" : streamerChannel;
    }

    /** 지금 붙어 있는 방에 걸린 스트리머 채널 — 방장이면 내 설정, 접속자면 방장이 내려준 값. */
    public static String roomStreamerChannelHere() {
        return isRoomActive() ? kfc.udp.core.config.P2PConfig.getStreamerChannel() : guestStreamerChannel;
    }

    /**
     * 지금 붙어 있는 방이 "방송 허용" 방인지 — 방장이면 내 설정 그대로, 접속자면 방장이 정원 마커에
     * 실어 보낸 값({@link #guestAllowBroadcast}). 방송인 등급의 추방·강퇴 권한이 여기 달려 있다.
     * <p>
     * 실제 권한 판정은 어차피 방장(서버) 쪽 {@code ExpelManager.handleRequest}가 자기 설정으로 다시
     * 하므로 이 값은 어디까지나 화면 표시용이다 — 이게 없으면 비허용 방에 들어간 방송인에게 강퇴
     * 버튼이 뻔히 보이는데 눌러도 아무 일도 안 일어난다.
     */
    public static boolean isBroadcastAllowedHere() {
        return isRoomActive() ? kfc.udp.core.config.P2PConfig.isAllowBroadcast() : guestAllowBroadcast;
    }

    /**
     * ESC 일시정지 화면에 넣은 인원 표시(N/M)를 몇 tick마다 다시 그릴지 —
     * refreshPauseMenuWidgets는 화면이 처음 열릴 때(AFTER_INIT)만 불려서 그
     * 순간의 인원 스냅샷을 텍스트에 박아넣고 끝이었다. ESC를 연 채로 누가
     * 들고나거나(호스트 기준 현재 인원) 방장이 정원을 바꿔도(접속자 기준
     * 최대 인원 — applyRoomSettings의 RoomRoles.broadcast 재전송 참고) 화면을
     * 닫았다 다시 열어야만 반영되던 문제를 고친다. 매 tick 다시 그리긴
     * 아까우니(버튼까지 다 지웠다 다시 만듦) 10틱(0.5초)마다만 갱신한다.
     */
    private static final int PAUSE_REFRESH_INTERVAL_TICKS = 10;
    private static int pauseRefreshCooldown = 0;

    /** 지금 붙어있는 세션이 커스텀 방 접속자 세션인지 — JOIN 시점에 세팅,
     * DISCONNECT 시점에 읽고 리셋한다({@link #pendingRoomListRedirect} 참고). */
    private static volatile boolean activeSessionIsRoomGuest = false;
    /** 이번 접속 세션에서 이미 "차단한 유저가 접속했다"고 알린 플레이어 — 사람마다 한 번만(클라이언트 스레드 전용). */
    private static final java.util.Set<java.util.UUID> warnedBlockedPlayers = new java.util.HashSet<>();
    /** 방 클릭 → 입장 전 확인(RoomMembersProbe)이 도는 중 — 연타로 접속이 두 번 시작되지 않게(클라이언트 스레드 전용). */
    private static boolean joinCheckInFlight = false;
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

    /** 이전 게스트가 실제로 나갈 때까지 미뤄둔 방 오픈 파라미터. null이면 대기 중인 게 없음. */
    private static PendingRoom pendingRoom = null;
    /** 퇴장 대기 상한 — 이 시각이 지나면 남은 사람이 있어도 방을 연다(영영 안 열리는 것 방지). */
    private static long pendingRoomDeadline = 0;
    private static final long PENDING_ROOM_MAX_WAIT_MS = 5_000;

    //? if >=26.1 {
    /*private record PendingRoom(GameType gameMode, int maxPlayers, boolean allowCheats,
                                boolean publicRoom, String title) {}
    *///?} else {
    private record PendingRoom(GameMode gameMode, int maxPlayers, boolean allowCheats,
                                boolean publicRoom, String title) {}
    //?}

    // "Custom Room"/"Join Room" 버튼 — 예전엔 안전 경고 팝업을 먼저 보여 줬지만, 그 내용은 이용 동의서 첫 장으로 합쳤다. 동의는 두 화면에 들어가는 순간
    // — 커스텀 방 만들기·방 들어가기 화면에 들어갈 때 딱 한 번(PublicConsent.ask) 받는다.
    //? if >=26.1 {
    /*private static void kfcudp$openWithSafetyWarning(net.minecraft.client.Minecraft client, Screen parent, Screen target) {
        kfc.udp.client.gui.consent.PublicConsent.ask(parent, () -> client.setScreenAndShow(target));
    }
    *///?} else {
    private static void kfcudp$openWithSafetyWarning(MinecraftClient client, Screen parent, Screen target) {
        kfc.udp.client.gui.consent.PublicConsent.ask(parent, () -> client.setScreen(target));
    }
    //?}

    // 26.3부터 publishServer에서 게임 모드 인자가 빠졌다 — 접속자 게임 모드는 IntegratedServerMaxPlayersMixin이
    // getForcedGameType을 가로채 방 게임 모드(activeGameMode)로 돌려준다.
    //? if >=26.3 {
    /*private static boolean kfcudp$publishServer(net.minecraft.client.server.IntegratedServer server,
            net.minecraft.world.level.GameType gameMode, boolean allowCheats, int lanPort) {
        return server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, allowCheats, lanPort);
    }
    *///?}
    //? if >=26.2 <26.3 {
    /*private static boolean kfcudp$publishServer(net.minecraft.client.server.IntegratedServer server,
            net.minecraft.world.level.GameType gameMode, boolean allowCheats, int lanPort) {
        return server.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, gameMode, allowCheats, lanPort);
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*private static boolean kfcudp$publishServer(net.minecraft.client.server.IntegratedServer server,
            net.minecraft.world.level.GameType gameMode, boolean allowCheats, int lanPort) {
        return server.publishServer(gameMode, allowCheats, lanPort);
    }
    *///?}

    // 바닐라 "Open to LAN"으로 이미 열려 있어 publishServer를 다시 못 부르는 경우(재바인드 실패) 접속자
    // 명령어 허용만 값을 갱신하는 경로.
    //
    // 월드 설정(WorldData#allowCommands)은 어느 버전에서도 건드리지 않는다 — 그건 level.dat에 저장돼서 방
    // 옵션 하나가 싱글 월드의 치트 설정을 영구히 바꿔버린다(랜 서버는 임시 값만 쓴다). 방장 치트는 월드 설정
    // 그대로 따라가고, 방 옵션은 접속자에게만 적용된다.
    //? if >=26.3 {
    /*private static void kfcudp$applyGuestCommandAccess(net.minecraft.client.server.IntegratedServer server, boolean allowCheats) {
        // 26.3은 이 값이 월드 설정과 함께 봐야 효력이 있어서, 접속자 권한 자체는
        // IntegratedServerMaxPlayersMixin이 방 옵션(activeAllowCheats)으로 답한다. 여기선 권한 재전송만 유발한다.
        // 값을 먼저 바꿔야 한다 — setGuestCommandAccess가 안에서 곧바로 전원 권한을 재전송하는데
        // (updatePermissions), 믹스인 동기화 훅은 TAIL이라 그때 옛 값이 나갔다. 그래서 켜도 안 되고
        // 꺼도 되는, 한 박자 늦은 권한이 재접속할 때까지 남았다.
        activeAllowCheats = allowCheats;
        server.setGuestCommandAccess(allowCheats);
    }
    *///?}
    //? if >=26.2 <26.3 {
    /*private static void kfcudp$applyGuestCommandAccess(net.minecraft.client.server.IntegratedServer server, boolean allowCheats) {
        server.getPlayerList().setAllowCommandsForAllPlayers(allowCheats);
        // 최초 publishServer() 때 한 번만 세팅되고 그 뒤론 아무도 안 건드려서, 나중에 PlayerList 값만
        // 갱신해도 다음 재전파 때 최초 값으로 되돌아간다 — 캐시 필드 자체도 같이 갱신해야 한다.
        server.setCommandsAllowedForOtherPlayers(allowCheats);
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*private static void kfcudp$applyGuestCommandAccess(net.minecraft.client.server.IntegratedServer server, boolean allowCheats) {
        server.getPlayerList().setAllowCommandsForAllPlayers(allowCheats);
        // 26.1.x는 PlayerList#isOp가 방장에 대해 allowCommandsForAllPlayers로도 폴백하므로
        // 별도 처리가 필요 없다.
    }
    *///?}

    // 이미 열려 있는 방의 접속자 게임 모드 갱신. 26.3은 그 필드가 없어져 IntegratedServerMaxPlayersMixin이
    // activeGameMode를 읽어 가므로 할 일이 없다.
    //? if >=26.3 {
    /*private static void kfcudp$setGuestGameMode(net.minecraft.client.server.IntegratedServer server, GameType gameMode) {}
    *///?}
    //? if >=26.1 <26.3 {
    /*private static void kfcudp$setGuestGameMode(net.minecraft.client.server.IntegratedServer server, GameType gameMode) {
        ((kfc.udp.client.mixin.host.IntegratedServerAccessor) server).kfcudp$setForcedGameMode(gameMode);
    }
    *///?}

    // 26.2부터 Minecraft#screen 필드가 없어지고 Minecraft#gui(Gui)로 화면 상태가
    // 옮겨갔다(javap로 확인) — 지금 떠 있는 화면을 물어보는 코드가 여러 군데(ESC
    // 인원 표시 실시간 갱신 등)라 여기 한 곳에서만 버전을 가른다.
    //? if >=26.2 {
    /*public static net.minecraft.client.gui.screens.Screen kfcudp$currentScreen(net.minecraft.client.Minecraft client) {
        return client.gui.screen();
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*public static net.minecraft.client.gui.screens.Screen kfcudp$currentScreen(net.minecraft.client.Minecraft client) {
        return client.screen;
    }
    *///?}

    // ── 에라별로 이름만 다른 클라이언트·서버 API 묶음 ────────────────────────────────
    // 이게 있어야 startCustomRoom/openRoomNow 같은 긴 본문을 에라별로 복붙하지 않고 한 벌만
    // 둘 수 있다(본문 공용, 시그니처 줄만 분기 — P2PBanManager의 명령어 실행부와 같은 방식).
    // 채팅 컴포넌트 생성(Text/Component)은 P2PBanManager.msg/msgKey를 그대로 쓴다.
    //? if >=26.1 {
    /*private static IntegratedServer kfcudp$hostServer(Minecraft client) {
        return client.getSingleplayerServer();
    }

    private static void kfcudp$tell(Minecraft client, net.minecraft.network.chat.Component text) {
        if (client.player != null) client.player.sendSystemMessage(text);
    }

    private static void kfcudp$closeScreenAndGrab(Minecraft client) {
        client.setScreenAndShow(null);
        client.mouseHandler.grabMouse();
    }

    private static void kfcudp$setScreen(Minecraft client, net.minecraft.client.gui.screens.Screen screen) {
        client.setScreenAndShow(screen);
    }

    private static int kfcudp$playerCount(IntegratedServer server) {
        return server.getPlayerCount();
    }

    private static boolean kfcudp$isPublished(IntegratedServer server) {
        return server.isPublished();
    }

    private static int kfcudp$lanPort(IntegratedServer server) {
        return server.getPort();
    }

    private static int kfcudp$freePort() {
        return net.minecraft.util.HttpUtil.getAvailablePort();
    }

    // 1.21.5~1.21.8 전용 경로(PlayerManagerAccessor) — 그 뒤로는 정원을 서버가 안 들고 있어서 할 일이 없다.
    private static void kfcudp$setMaxPlayers(IntegratedServer server, int maxPlayers) {}

    private static void kfcudp$sendCommandTrees(IntegratedServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            server.getPlayerList().sendPlayerPermissionLevel(sp); // 권한 레벨 + 명령어 트리
        }
    }

    private static java.util.UUID kfcudp$uuid(net.minecraft.world.entity.player.Player player) {
        return player.getUUID();
    }

    // 내 모드가 배포본보다 낮으면 채팅 안내(서버 version.json 의 notice 가 있으면 다음 줄에), 아니면 null.
    // (이 구역은 Stonecutter 가 주석으로 감싸므로 블록 주석을 쓰면 안 된다)
    private static net.minecraft.network.chat.Component kfcudp$outdatedMessage() {
        if (!kfc.udp.core.signaling.ModVersionCheck.isOutdated()) return null;
        // 서명 확인된 새 버전이 있으면 둘째 줄에 [클릭하여 업데이트] 하나만(다운로드 링크 없음, 앞에 공백 없이), 없으면 예전 안내 글자만
        boolean pending = kfc.udp.core.signaling.ModVersionCheck.updatePending();
        net.minecraft.network.chat.MutableComponent m = net.minecraft.network.chat.Component.translatable(
                pending ? "instant-p2p.msg.outdated_short" : "instant-p2p.msg.outdated", kfc.udp.core.config.P2PConfig.MOD_VERSION,
                kfc.udp.core.signaling.ModVersionCheck.latestVersion());
        if (pending) m.append("\n").append(net.minecraft.network.chat.Component.translatable("instant-p2p.msg.outdated_update_click")
                .setStyle(kfcudp$runOnClick(Style.EMPTY.withColor(ChatFormatting.AQUA).withUnderlined(true), "/ip2p_update")));
        String n = kfc.udp.core.signaling.ModVersionCheck.notice();
        if (!n.isBlank()) m.append("\n§7" + n);
        return m;
    }

    private static net.minecraft.network.chat.Component kfcudp$inviteMessage(String code) {
        return net.minecraft.network.chat.Component.empty()
                .append(net.minecraft.network.chat.Component.translatable("instant-p2p.msg.invite_prefix"))
                .append(net.minecraft.network.chat.Component.translatable("instant-p2p.msg.invite_copy").setStyle(Style.EMPTY
                        .withColor(ChatFormatting.YELLOW)
                        .withUnderlined(true)
                        .withClickEvent(new ClickEvent.CopyToClipboard(code))));
    }
    *///?} else {
    private static IntegratedServer kfcudp$hostServer(MinecraftClient client) {
        return client.getServer();
    }

    private static void kfcudp$tell(MinecraftClient client, Text text) {
        if (client.player != null) client.player.sendMessage(text, false);
    }

    private static void kfcudp$closeScreenAndGrab(MinecraftClient client) {
        client.setScreen(null);
        client.mouse.lockCursor();
    }

    private static void kfcudp$setScreen(MinecraftClient client, Screen screen) {
        client.setScreen(screen);
    }

    private static int kfcudp$playerCount(IntegratedServer server) {
        return server.getCurrentPlayerCount();
    }

    private static boolean kfcudp$isPublished(IntegratedServer server) {
        return server.isRemote();
    }

    private static int kfcudp$lanPort(IntegratedServer server) {
        return server.getServerPort();
    }

    private static int kfcudp$freePort() {
        return net.minecraft.util.NetworkUtils.findLocalPort();
    }

    private static void kfcudp$setMaxPlayers(IntegratedServer server, int maxPlayers) {
        //? if <1.21.9 {
        // 1.21.5~1.21.8: PlayerManager#maxPlayers는 생성자에서만 정해지는 final 필드라
        // PlayerManagerAccessor(Mixin @Accessor)로 직접 덮어써야 실제로 8명 이상 들어올 수 있다.
        ((kfc.udp.client.mixin.host.PlayerManagerAccessor) server.getPlayerManager())
                .kfcudp$setMaxPlayers(maxPlayers);
        //?}
    }

    private static void kfcudp$sendCommandTrees(IntegratedServer server) {
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            server.getPlayerManager().sendCommandTree(sp); // 권한 레벨 + 명령어 트리
        }
    }

    private static java.util.UUID kfcudp$uuid(net.minecraft.entity.player.PlayerEntity player) {
        return player.getUuid();
    }

    /** 내 모드가 배포본보다 낮으면 채팅 안내(서버 version.json 의 notice 가 있으면 다음 줄에), 아니면 null. */
    private static Text kfcudp$outdatedMessage() {
        if (!kfc.udp.core.signaling.ModVersionCheck.isOutdated()) return null;
        // 서명 확인된 새 버전이 있으면 둘째 줄에 [클릭하여 업데이트] 하나만(다운로드 링크 없음, 앞에 공백 없이), 없으면 예전 안내 글자만
        boolean pending = kfc.udp.core.signaling.ModVersionCheck.updatePending();
        net.minecraft.text.MutableText m = Text.translatable(pending ? "instant-p2p.msg.outdated_short" : "instant-p2p.msg.outdated",
                kfc.udp.core.config.P2PConfig.MOD_VERSION, kfc.udp.core.signaling.ModVersionCheck.latestVersion());
        if (pending) m.append("\n").append(Text.translatable("instant-p2p.msg.outdated_update_click")
                .setStyle(kfcudp$runOnClick(Style.EMPTY.withColor(Formatting.AQUA).withUnderline(true), "/ip2p_update")));
        String n = kfc.udp.core.signaling.ModVersionCheck.notice();
        if (!n.isBlank()) m.append("\n§7" + n);
        return m;
    }

    private static Text kfcudp$inviteMessage(String code) {
        return Text.empty()
                .append(Text.translatable("instant-p2p.msg.invite_prefix"))
                .append(Text.translatable("instant-p2p.msg.invite_copy").setStyle(kfcudp$copyOnClick(Style.EMPTY
                        .withColor(Formatting.YELLOW)
                        .withUnderline(true), code)));
    }
    //?}

    // 방 종료 경로(closeRoomFromMenu/closeRoomCompletely/closeRoomGracefully/kickBlockedPlayer)
    // 공용 — 여기도 에라 차이가 API 이름뿐이라 본문을 한 벌로 둔다.
    //? if >=26.1 {
    /*private static Minecraft kfcudp$client() {
        return Minecraft.getInstance();
    }

    // 새 접속만 막고 이미 붙어 있는 연결(방장 포함)은 안 건드린다 — closeRoomCompletely 주석 참고.
    private static void kfcudp$stopListening(IntegratedServer server) {
        server.getConnection().stop();
    }

    private static GameType kfcudp$defaultGameMode() {
        return GameType.ADVENTURE;
    }

    private static void kfcudp$showSavingLevelScreen() {
        Minecraft.getInstance().setScreenAndShow(
                new GenericMessageScreen(Component.translatable("menu.savingLevel")));
    }

    // 이미 서버 스레드면 즉시, 아니면 큐잉 후 완료까지 대기 — closeRoomGracefully 주석 참고.
    private static void kfcudp$submitAndJoin(IntegratedServer server, Runnable task) {
        server.executeBlocking(task);
    }

    private static void kfcudp$disconnectGuests(IntegratedServer server, String key) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (P2PBanManager.isHost(server, sp)) continue;
            sp.connection.disconnect(Component.translatable(key));
        }
    }

    private static void kfcudp$disconnectByUuid(IntegratedServer server, java.util.UUID id, String key) {
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null && !P2PBanManager.isHost(server, sp)) {
            sp.connection.disconnect(Component.translatable(key));
        }
    }
    *///?} else {
    private static MinecraftClient kfcudp$client() {
        return MinecraftClient.getInstance();
    }

    // 새 접속만 막고 이미 붙어 있는 연결(방장 포함)은 안 건드린다 — closeRoomCompletely 주석 참고.
    private static void kfcudp$stopListening(IntegratedServer server) {
        server.getNetworkIo().stop();
    }

    private static GameMode kfcudp$defaultGameMode() {
        return GameMode.ADVENTURE;
    }

    private static void kfcudp$showSavingLevelScreen() {
        MinecraftClient.getInstance().setScreenAndRender(
                new MessageScreen(Text.translatable("menu.savingLevel")));
    }

    // 이미 서버 스레드면 즉시, 아니면 큐잉 후 완료까지 대기 — closeRoomGracefully 주석 참고.
    private static void kfcudp$submitAndJoin(IntegratedServer server, Runnable task) {
        server.submitAndJoin(task);
    }

    private static void kfcudp$disconnectGuests(IntegratedServer server, String key) {
        for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
            if (P2PBanManager.isHost(server, sp)) continue;
            sp.networkHandler.disconnect(Text.translatable(key));
        }
    }

    private static void kfcudp$disconnectByUuid(IntegratedServer server, java.util.UUID id, String key) {
        ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
        if (sp != null && !P2PBanManager.isHost(server, sp)) {
            sp.networkHandler.disconnect(Text.translatable(key));
        }
    }

    public static Screen kfcudp$currentScreen(MinecraftClient client) {
        return client.currentScreen;
    }
    //?}

    // 바닐라 "Open to LAN"으로 이미 열려 있어 publishServer/openToLan을 다시 못 부르는 경우
    // 접속자 게임 모드·명령어 허용만 값으로 갱신하는 경로 — 26.x는 위 kfcudp$applyGuestCommandAccess/
    // kfcudp$setGuestGameMode 3단 분기가 이미 처리하고, Yarn은 여기서 한 번에 한다.
    //? if <26.1 {
    private static void kfcudp$applyGuestCommandAccess(IntegratedServer server, boolean allowCheats) {
        server.getPlayerManager().setCheatsAllowed(allowCheats);
    }

    private static void kfcudp$setGuestGameMode(IntegratedServer server, GameMode gameMode) {
        ((kfc.udp.client.mixin.host.IntegratedServerAccessor) server).kfcudp$setForcedGameMode(gameMode);
    }

    private static void kfcudp$publishServer(IntegratedServer server, GameMode gameMode, boolean allowCheats, int lanPort) {
        server.openToLan(gameMode, allowCheats, lanPort);
    }
    //?}

    // 초대 코드 채팅의 "클릭하면 복사" 스타일. ClickEvent가 1.21.5부터 레코드(CopyToClipboard)로
    // 바뀌어서 그 전 버전은 Action 생성자를 쓴다.
    //? if >=1.21.5 <26.1 {
    private static Style kfcudp$copyOnClick(Style style, String code) {
        return style.withClickEvent(new ClickEvent.CopyToClipboard(code));
    }
    //?}
    //? if <1.21.5 {
    /*private static Style kfcudp$copyOnClick(Style style, String code) {
        return style.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, code));
    }
    *///?}

    // 구버전 안내의 "누르면 다운로드 페이지" 스타일(url 은 ModVersionCheck 가 https 만 남긴다). 바닐라가 열기 전에 링크 확인 창을 띄운다.
    // OpenUrl 레코드는 1.21.5부터 두 에라가 이름이 같다.
    //? if >=1.21.5 {
    private static Style kfcudp$openOnClick(Style style, String url) {
        return style.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(url)));
    }

    // 채팅에서 눌러 클라이언트 명령을 실행한다(/ip2p_update — UpdateNotifier)
    private static Style kfcudp$runOnClick(Style style, String command) {
        return style.withClickEvent(new ClickEvent.RunCommand(command));
    }
    //?} else {
    /*private static Style kfcudp$openOnClick(Style style, String url) {
        return style.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url));
    }

    private static Style kfcudp$runOnClick(Style style, String command) {
        return style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
    }
    *///?}

    //? if >=26.1 {
    /*private static final java.util.Map<net.minecraft.client.gui.screens.Screen, java.util.List<net.minecraft.client.gui.components.AbstractWidget>>
            kfcudp$injectedWidgets = new java.util.WeakHashMap<>();

    @Override
    public void onInitializeClient() {
        JreGuard.check(); // 취약한 Java 에서는 여기서 멈춘다
        kfc.udp.core.Core.install(new ClientCoreEnv());
        kfc.udp.core.hostlog.HostEventLog.setActive(KfcudpClient::isRoomActive); // 방장 기록은 이 모드로 연 방에서만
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
        kfc.udp.client.room.SessionRosterEvents.register();
        kfc.udp.client.chatguard.ChatContextEvents.register();
        kfc.udp.client.update.UpdateNotifier.register(); // 새 버전 알림: 채팅 [업데이트] 명령·10분 주기 확인
        DevAuto.register(); // 개발 환경에서만, -Dkfcudp.dev.auto=host 일 때만 일한다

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
                        if (!(w instanceof Button) && vanillaTitle.equals(w.getMessage())) w.visible = false;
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
                ScreenEvents.afterExtract(screen).register((s, context, mouseX, mouseY, delta) -> {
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
        // server.getPlayerList().size()를 그 자리에서 스냅샷하지 않고 activeGuestCount를
        // 직접 증감시키는 이유는 그 필드 선언부 주석 참고 — 인원 변경 시 목록이 간헐적으로
        // 잘못 갱신되던 문제의 원인이었다.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            kfc.udp.client.chatguard.ChatGuard.noteServer(server);
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            kfc.udp.client.moderation.AdmitGate.onJoin(server, handler.player); // 켜 둔 방이면 새 접속자는 관전으로 시작한다
            kfc.udp.core.hostlog.HostEventLog.join(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile())); // 방장 기록(공개 방만)
            activeGuestCount++;
            if (activePublicRoom) {
                QuicBridge.updatePublicRoomPlayerCount(activeGuestCount + 1, activeMaxPlayers);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            kfc.udp.client.chatguard.ChatGuard.forget(P2PBanManager.profileId(handler.player.getGameProfile())); // 채팅 도배 기록은 나가면 지운다
            kfc.udp.client.moderation.AdmitGate.onLeave(server, P2PBanManager.profileId(handler.player.getGameProfile()));
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            activeGuestCount = Math.max(0, activeGuestCount - 1);
            kfc.udp.core.hostlog.HostEventLog.leave(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile()));
            if (activePublicRoom) {
                QuicBridge.updatePublicRoomPlayerCount(activeGuestCount + 1, activeMaxPlayers);
            }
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
            String roleKey = DevBadge.roleMessageKey(client.player.getUUID());
            if (roleKey != null) {
                net.minecraft.network.chat.MutableComponent line = Component.translatable(roleKey);
                // 특혜가 꺼져 있으면(DevBadge.PERKS_ENABLED) 괄호도 안 붙인다 — 안내와 실제가 달라지면 안 된다.
                if (DevBadge.hasPerk(client.player.getUUID())) line.append(Component.translatable("instant-p2p.msg.perk_note"));
                // 등급자(개발자·서포터·방송인 전부, ExpelManager.priority>0) 전원에게 공통 안내 —
                // 플레이어 차단 화면에서 강퇴·임시밴 권한이 있다는 걸 접속 즉시 알려준다.
                if (kfc.udp.client.moderation.ExpelManager.priority(client.player.getUUID()) > 0) {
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
            guestRoomMaxPlayers = 0;
            guestHostUuid = null;
            guestAllowBroadcast = false;
            guestStreamerChannel = "";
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
    private static final java.util.Map<net.minecraft.client.gui.screen.Screen, java.util.List<net.minecraft.client.gui.widget.ClickableWidget>>
            kfcudp$injectedWidgets = new java.util.WeakHashMap<>();

    @Override
    public void onInitializeClient() {
        JreGuard.check(); // 취약한 Java 에서는 여기서 멈춘다
        kfc.udp.core.Core.install(new ClientCoreEnv());
        kfc.udp.core.hostlog.HostEventLog.setActive(KfcudpClient::isRoomActive); // 방장 기록은 이 모드로 연 방에서만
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
        kfc.udp.client.room.SessionRosterEvents.register();
        kfc.udp.client.chatguard.ChatContextEvents.register();
        kfc.udp.client.update.UpdateNotifier.register(); // 새 버전 알림: 채팅 [업데이트] 명령·10분 주기 확인
        DevAuto.register(); // 개발 환경에서만, -Dkfcudp.dev.auto=host 일 때만 일한다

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
                        if (!(w instanceof ButtonWidget) && vanillaTitle.equals(w.getMessage())) w.visible = false;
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
        // server.getPlayerManager().getPlayerList().size()를 그 자리에서 스냅샷하지
        // 않고 activeGuestCount를 직접 증감시키는 이유는 그 필드 선언부 주석 참고 —
        // 인원 변경 시 목록이 간헐적으로 잘못 갱신되던 문제의 원인이었다.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            kfc.udp.client.chatguard.ChatGuard.noteServer(server);
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            kfc.udp.client.moderation.AdmitGate.onJoin(server, handler.player); // 켜 둔 방이면 새 접속자는 관전으로 시작한다
            kfc.udp.core.hostlog.HostEventLog.join(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile())); // 방장 기록(공개 방만)
            activeGuestCount++;
            if (activePublicRoom) {
                QuicBridge.updatePublicRoomPlayerCount(activeGuestCount + 1, activeMaxPlayers);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            kfc.udp.client.chatguard.ChatGuard.forget(P2PBanManager.profileId(handler.player.getGameProfile())); // 채팅 도배 기록은 나가면 지운다
            kfc.udp.client.moderation.AdmitGate.onLeave(server, P2PBanManager.profileId(handler.player.getGameProfile()));
            if (activeInviteCode == null || P2PBanManager.isHost(server, handler.player)) return;
            activeGuestCount = Math.max(0, activeGuestCount - 1);
            kfc.udp.core.hostlog.HostEventLog.leave(P2PBanManager.profileId(handler.player.getGameProfile()).toString(), P2PBanManager.profileName(handler.player.getGameProfile()));
            if (activePublicRoom) {
                QuicBridge.updatePublicRoomPlayerCount(activeGuestCount + 1, activeMaxPlayers);
            }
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
            String roleKey = DevBadge.roleMessageKey(client.player.getUuid());
            if (roleKey != null) {
                net.minecraft.text.MutableText line = Text.translatable(roleKey);
                // 특혜가 꺼져 있으면(DevBadge.PERKS_ENABLED) 괄호도 안 붙인다 — 안내와 실제가 달라지면 안 된다.
                if (DevBadge.hasPerk(client.player.getUuid())) line.append(Text.translatable("instant-p2p.msg.perk_note"));
                // 등급자(개발자·서포터·방송인 전부, ExpelManager.priority>0) 전원에게 공통 안내 —
                // 플레이어 차단 화면에서 강퇴·임시밴 권한이 있다는 걸 접속 즉시 알려준다.
                if (kfc.udp.client.moderation.ExpelManager.priority(client.player.getUuid()) > 0) {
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
            guestRoomMaxPlayers = 0;
            guestHostUuid = null;
            guestAllowBroadcast = false;
            guestStreamerChannel = "";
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

    /**
     * 접속 중인 <b>전원</b>의 탭 목록 표시 이름을 다시 보낸다.
     * <p>
     * 탭 목록 이름은 접속 시점에 딱 한 번만 계산돼 전송된다(DevBadgeMixin 클래스 주석 참고) —
     * 그 뒤에 배지가 달라지면 재전송 없이는 방이 닫힐 때까지 옛 배지가 그대로 남는다. 두 경우에 쓴다:
     * <ul>
     *   <li>방을 여는 순간 — 방장은 이미 싱글플레이로 로그인해 있던 상태에서 방만 여는 거라, 최초
     *       계산 시점엔 DevBadge.isHostPlayer가 아직 false였다. 그래서 방장 본인의 📶가 이름표·
     *       채팅엔 바로 붙어도(둘 다 매번 새로 계산됨) 탭 목록엔 안 붙었다.</li>
     *   <li>roles.json이 바뀌어 등급 배지가 달라졌을 때(RoomRoles.ensureFreshForLogin).</li>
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
        if (!kfc.udp.client.gui.consent.PublicConsent.hasAll()) return; // 이용 동의서에 동의한 계정만 방을 연다(초대코드 방 포함 — 화면 밖 경로까지 막는다)
        // 방송인이면 중계 통신 강제 안내를 먼저 띄운다 — 계속하면 같은 인자로 다시 불리고, 그때는 여기를 그냥 지난다.
        if (kfc.udp.client.gui.safety.RelayNoticeScreen.gate(kfcudp$currentScreen(client),
                () -> startCustomRoom(client, gameMode, maxPlayers, allowCheats, publicRoom, title))) return;

        IntegratedServer server = kfcudp$hostServer(client);
        if (server == null) {
            kfcudp$tell(client, P2PBanManager.msgKey("instant-p2p.msg.singleplay_only"));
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
    /*private static void openRoomNow(Minecraft client,
                                     GameType gameMode, int maxPlayers, boolean allowCheats,
                                     boolean publicRoom, String title) {
    *///?} else {
    private static void openRoomNow(MinecraftClient client,
                                     GameMode gameMode, int maxPlayers, boolean allowCheats,
                                     boolean publicRoom, String title) {
    //?}
        if (client.player == null) return;
        if (!kfc.udp.client.gui.consent.PublicConsent.hasAll()) return; // 이용 동의서에 동의한 계정만 방을 연다(초대코드 방 포함 — 화면 밖 경로까지 막는다)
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

        try {
            QuicBridge.startHost(code, "127.0.0.1:" + finalPort);
            kfc.udp.core.hostlog.HostEventLog.beatNow(); // 첫 하트비트를 바로 — 타이머를 기다리면 서버의 유예 시간(20초)을 넘길 수 있다
        } catch (Exception e) {
            LOG.error("[instant-p2p] Failed to start host: {}", e.getMessage(), e);
            // 랑데부 서버가 방장 연결을 거절한 경우 — 401 정품 인증 안 됨, 403 차단된 계정.
            String m = String.valueOf(e.getMessage());
            kfcudp$tell(client, P2PBanManager.msgKey(m.contains(" 401") ? "instant-p2p.msg.host_need_premium"
                    : m.contains(" 426") ? "instant-p2p.msg.host_outdated"
                    : m.contains(" 403") ? "instant-p2p.msg.host_restricted" : "instant-p2p.msg.host_failed"));
            return;
        }
        // 방 제목을 비워뒀으면 "Room - 방장 닉네임" — 초대 코드는 목록·채팅에 드러나지 않게 쓰지 않는다.
        if (publicRoom && title.isEmpty()) {
            title = "Room - " + client.player.getName().getString();
        }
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

        kfcudp$closeScreenAndGrab(client);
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
        if (publicRoom && title.isEmpty()) {
            title = "Room - " + client.player.getName().getString();
        }
        // 채널도 제목/정원과 마찬가지로 "적용" 버튼 전용 경로로만 여기 들어오므로
        // 스팸 걱정 없이 바로 반영한다 — 예전엔 채널만 바뀐 경우를 안 쳐서, 초대 코드를
        // 재생성(방 재시작)해야만 새 채널이 실제 공지에 반영되는 것처럼 보였다.
        String channel = kfc.udp.core.config.P2PConfig.getChannelKey();
        boolean publicChanged = publicRoom != activePublicRoom
                || (publicRoom && !title.equals(activeTitle))
                || (publicRoom && maxPlayers != oldMaxPlayers)
                || (publicRoom && !channel.equals(activeChannel))
                // 방송 허용만 바뀐 경우도 여기서 같이 재공지한다 — 안 그러면 태그가 안 바뀐 옛 값 그대로
                // 남아서, 다음 접속자 입/퇴장으로 저절로 재공지될 때까지 접속자 목록의 방송 필터가
                // 낡은 상태를 계속 보여준다.
                || (publicRoom && allowBroadcastChanged);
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
        if (publicRoom && title.isEmpty()) {
            title = "Room - " + client.player.getName().getString();
        }
        // 채널도 제목/정원과 마찬가지로 "적용" 버튼 전용 경로로만 여기 들어오므로
        // 스팸 걱정 없이 바로 반영한다 — 예전엔 채널만 바뀐 경우를 안 쳐서, 초대 코드를
        // 재생성(방 재시작)해야만 새 채널이 실제 공지에 반영되는 것처럼 보였다.
        String channel = kfc.udp.core.config.P2PConfig.getChannelKey();
        boolean publicChanged = publicRoom != activePublicRoom
                || (publicRoom && !title.equals(activeTitle))
                || (publicRoom && maxPlayers != oldMaxPlayers)
                || (publicRoom && !channel.equals(activeChannel))
                // 방송 허용만 바뀐 경우도 여기서 같이 재공지한다 — 안 그러면 태그가 안 바뀐 옛 값 그대로
                // 남아서, 다음 접속자 입/퇴장으로 저절로 재공지될 때까지 접속자 목록의 방송 필터가
                // 낡은 상태를 계속 보여준다.
                || (publicRoom && allowBroadcastChanged);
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

    private static void cancelInvite() {
        cancelInvite(null, false);
    }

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
    /*private static void refreshPauseMenuWidgets(Minecraft client, Screen screen) {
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
            hidden.visible = false;
            undos.add(() -> hidden.visible = true);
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
            String roleKey = me == null ? null : DevBadge.rolePauseKey(me);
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
                if (DevBadge.hasPerk(me)) {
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
    private static void refreshPauseMenuWidgets(MinecraftClient client, Screen screen) {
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
            hidden.visible = false;
            undos.add(() -> hidden.visible = true);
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
            String roleKey = me == null ? null : DevBadge.rolePauseKey(me);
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
                if (DevBadge.hasPerk(me)) {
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
    /*private static void closeRoomCompletely(Minecraft client) {
    *///?} else {
    private static void closeRoomCompletely(MinecraftClient client) {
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
        activeMaxPlayers = 8;
        activeAllowCheats = false;
        activePublicRoom = false;
        activeTitle = null;
        activeChannel = "";
    }

    private static void cancelInvite(IntegratedServer explicitServer, boolean waitForClose) {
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
        if (activeInviteCode != null) cancelInvite(explicitServer, false);
    }

    // IntegratedServerStopMixin(stop/halt HEAD)이 호출한다 — 실제로 방을 정리하는
    // 건 거의 항상 이쪽이고, 이 지점은 렌더 스레드다. 그대로 블로킹해서 기다리면
    // "Saving level" 화면을 그릴 기회조차 없이 그 프레임에 멈춘 것처럼 보인다
    // (렌더 루프 자체가 우리 sleep 안에 갇히므로) — 블로킹 전에 그 화면을 먼저
    // 강제로 한 프레임 그려서 바닐라가 종료할 때와 똑같이 보이게 한다.
    public static void kfcudp$onIntegratedServerStopping(IntegratedServer explicitServer) {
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
    private static void closeRoomGracefully(IntegratedServer explicitServer, boolean waitForClose) {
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
        kfcudp$delayedStopHost(waitForClose);
    }

    // 연달아 새 방을 열면 startCustomRoom → QuicBridge.startHost가 이미 이전
    // 인스턴스를 동기적으로 닫아 둔다 — 그 사이 새 방이 열리지 않았을 때만(토큰이
    // 여전히 현재 호스트일 때만) 실제로 멈춘다. waitForClose면("Saving level" 화면을
    // 이미 그려 둔 월드 종료 경로) 이 지연 자체가 호출자를 블로킹하고, 아니면(방
    // 재생성) 별도 스레드로 흘려보내 게임을 안 멈추게 한다.
    private static void kfcudp$delayedStopHost(boolean waitForClose) {
        Object hostToken = QuicBridge.currentHostToken();
        if (waitForClose) {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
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

    private static String generateCode() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    /**
     * RoomListScreen 하단 코드 입력·방 목록 클릭·빠른 시작 공용 — 코드로 접속.
     * <p>
     * 접속을 시작하기 전에 방에 내가 차단한 유저가 있는지 먼저 확인한다(RoomMembersProbe, 네트워크라 별도 스레드).
     * 있으면 네/아니오 창을 띄워 "네"일 때만 접속하고, "아니오"면 누른 화면(방 목록)으로 돌아간다.
     */
    //? if >=26.1 {
    /*public static void joinRoomByCode(Minecraft client, Screen parent, String code) {
    *///?} else {
    public static void joinRoomByCode(MinecraftClient client, Screen parent, String code) {
    //?}
        if (joinCheckInFlight) return;
        joinCheckInFlight = true;
        Screen current = kfcudp$currentScreen(client);
        Thread t = new Thread(() -> {
            java.util.List<String> blocked = kfc.udp.core.room.RoomMembersProbe.blockedPlayerNames(code);
            client.execute(() -> {
                joinCheckInFlight = false;
                if (kfcudp$currentScreen(client) != current) return; // 확인하는 사이 화면을 벗어났으면 접속하지 않는다
                // 차단한 유저가 있으면 방 목록 화면 위에 팝업으로 묻는다 — "아니오"(또는 10초 경과)면 그 화면 그대로.
                if (!blocked.isEmpty() && current instanceof RoomListScreen roomList) {
                    roomList.confirmBlockedJoin(blocked, () -> connectToRoom(client, parent, code));
                    return;
                }
                connectToRoom(client, parent, code);
            });
        }, "instant-p2p-join-check");
        t.setDaemon(true);
        t.start();
    }

    // 주소/서버정보 타입과 접속 진입점 이름이 통째로 달라(ServerData/ServerInfo,
    // startConnecting/connect) 여기만 에라별 본문을 따로 둔다.
    //? if >=26.1 {
    /*private static void connectToRoom(Minecraft client, Screen parent, String code) {
        String address = "quic." + code;
        ServerAddress serverAddress = ServerAddress.parseString(address);
        ServerData serverInfo = new ServerData(
                Component.translatable("instant-p2p.join_room.server_name").getString(), address, ServerData.Type.OTHER);
        ConnectScreen.startConnecting(parent, client, serverAddress, serverInfo, false, null);
    }
    *///?} else {
    private static void connectToRoom(MinecraftClient client, Screen parent, String code) {
        String address = "quic." + code;
        ServerAddress serverAddress = ServerAddress.parse(address);
        ServerInfo serverInfo = new ServerInfo(
                Text.translatable("instant-p2p.join_room.server_name").getString(), address, ServerInfo.ServerType.OTHER);
        ConnectScreen.connect(parent, client, serverAddress, serverInfo, false, null);
    }
    //?}
}
