package kfc.udp.client;
import kfc.udp.core.moderation.BanList;

import kfc.udp.client.moderation.P2PBanManager;
import kfc.udp.core.quic.QuicBridge;
import kfc.udp.core.signaling.BuildProof;
import kfc.udp.core.signaling.MojangAuth;
import kfc.udp.core.util.L10n;
import kfc.udp.core.config.P2PConfig;
import kfc.udp.core.AuthProvider;
import kfc.udp.core.CoreEnv;
import kfc.udp.core.PublicRoomEnv;
import kfc.udp.core.quic.HostHooks;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** 클라이언트 모드가 코어에 제공하는 환경 — 마인크래프트·설정·인증을 아는 코드는 전부 여기 걸려 있다. */
public final class ClientCoreEnv implements CoreEnv {

    private static final AuthProvider AUTH = new AuthProvider() {
        @Override public String ensureToken() { return MojangAuth.ensureToken(); }
        @Override public void invalidate() { MojangAuth.invalidate(); }
        @Override public String[] turnCredentials() { return MojangAuth.turnCredentials(); }
        @Override public String withToken(String url) { return MojangAuth.withToken(url); }
    };

    private static final PublicRoomEnv PUBLIC = new PublicRoomEnv() {
        @Override public String announcedChannel() { return P2PConfig.announcedChannel(); }
        @Override public boolean channelAnd() { return P2PConfig.isChannelAnd(); }
        @Override public String bannedPlayerHashes(String roomCode) { return BanList.encodeBannedPlayerHashes(roomCode); }
    };

    /** 방장 쪽이 게임에 기대는 부분 — 예전 QuicBridge.GAME_HOOKS. */
    private static final HostHooks HOOKS = new HostHooks() {
        @Override public boolean relayOnlyNow() { return P2PConfig.isRelayOnly(); }
        @Override public String authToken() { return MojangAuth.ensureToken(); }
        @Override public void authRejected() { MojangAuth.invalidate(); }
        @Override public String clientInfo() { return ClientCoreEnv.info(); }
        @Override public String roomInfo() { return kfc.udp.client.room.RoomHosting.roomInfoJson(); }
        @Override public String roomAcl() { return BanList.aclJson(); }
        @Override public void onSignaling(boolean up, String reason) { kfc.udp.client.room.HostCallbacks.onSignalingState(up, reason); }
        @Override public void onFloodDefense(boolean on) { kfc.udp.client.room.HostCallbacks.onFloodDefense(on); }
        @Override public void onServerNotice(String notice) { kfc.udp.client.room.HostCallbacks.onServerNotice(notice); }
        @Override public String chatWindow(long fromMs, long toMs, String room) { return QuicBridge.chatWindowJson(fromMs, toMs, room); }
        @Override public com.google.gson.JsonArray signTexts(com.google.gson.JsonArray items) { return kfc.udp.client.hostlog.SignSnapshot.hostAnswer(items); }
        @Override public com.google.gson.JsonArray bookHashes(com.google.gson.JsonArray items) { return kfc.udp.client.hostlog.BookSnapshot.hostAnswer(items); }
        @Override public void registerTunnelPort(int localPort, String realIp) { BanList.registerTunnelPort(localPort, realIp); }
        @Override public void unregisterTunnelPort(int localPort) { BanList.unregisterTunnelPort(localPort); }
        @Override public void registerTunnelType(int localPort, java.util.function.Supplier<Boolean> relayed) { BanList.registerTunnelType(localPort, relayed); }
        @Override public void registerConnectionType(String realIp, boolean usesRelay) { BanList.registerConnectionType(realIp, usesRelay); }
        @Override public String onlinePlayerHashes(String roomId) { return BanList.encodeOnlinePlayerHashes(roomId); }
    };

    /** 로더가 아는 버전을 코어 설정에 넣는다 — 코어(P2PConfig)는 Fabric/NeoForge API 를 모른다. */
    public ClientCoreEnv() {
        java.util.function.Function<String, String> ver = id -> net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
        P2PConfig.initVersions(ver.apply("minecraft"), ver.apply("instant-p2p"));
        P2PConfig.MC_PROTOCOL = net.minecraft.SharedConstants.getProtocolVersion();
    }

    @Override public String modVersion() { return P2PConfig.MOD_VERSION; }
    @Override public String mcVersion() { return P2PConfig.MC_VERSION; }
    // ViaFabricPlus 안에 든 ViaVersion 은 접속 쪽 전용이라 방장 변환기가 아니다 — ViaFabric 이 있거나, ViaFabricPlus 없이 ViaVersion 이 있을 때만
    private static boolean loaded(String id) { return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(id).isPresent(); }
    @Override public boolean acceptsNewerClients() { return loaded("viafabric") || loaded("viaversion") && !loaded("viafabricplus"); }
    @Override public boolean acceptsOlderClients() { return acceptsNewerClients() && loaded("viabackwards"); }
    @Override public int mcProtocol() { return net.minecraft.SharedConstants.getProtocolVersion(); }
    @Override public String signalingUrl() { return P2PConfig.SIGNALING_URL; }
    @Override public String signalingHttpUrl() { return P2PConfig.SIGNALING_HTTP_URL; }
    @Override public String stunUrl() { return P2PConfig.STUN_URL; }
    @Override public String turnUrl() { return P2PConfig.TURN_URL; }
    @Override public boolean relayOnly() { return P2PConfig.isRelayOnly(); }
    @Override public AuthProvider auth() { return AUTH; }
    @Override public String t(String key) {
        try {
            //? if >=26.1 {
            /*return net.minecraft.client.resources.language.I18n.get("instant-p2p." + key);
            *///?} else {
            return net.minecraft.client.resource.language.I18n.translate("instant-p2p." + key);
            //?}
        } catch (Throwable t) {
            return key;
        }
    }

    @Override public java.nio.file.Path ownJar() {
        var container = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("instant-p2p").orElse(null);
        if (container == null) return null;
        for (java.nio.file.Path p : container.getOrigin().getPaths()) {
            if (java.nio.file.Files.isRegularFile(p) && p.getFileName().toString().endsWith(".jar")) return p;
        }
        return null;
    }

    /** 플레이어의 게임 세션 — 마크 버전마다 갈리는 접근은 여기에만 둔다(모장 계정 확인 흐름은 core 의 MojangAuth/SessionAuth). */
    private static final kfc.udp.core.auth.McSession SESSION = new kfc.udp.core.auth.McSession() {
        //? if >=26.1 {
        /*@Override public java.util.UUID uuid() { return net.minecraft.client.Minecraft.getInstance().getUser().getProfileId(); }
        @Override public String accessToken() { return net.minecraft.client.Minecraft.getInstance().getUser().getAccessToken(); }
        @Override public String name() { return net.minecraft.client.Minecraft.getInstance().getUser().getName(); }
        @Override public void joinServer(java.util.UUID id, String accessToken, String serverId) throws Exception {
            net.minecraft.client.Minecraft.getInstance().services().sessionService().joinServer(id, accessToken, serverId);
        }
        *///?}
        //? if >=1.21.9 <26.1 {
        /*@Override public java.util.UUID uuid() { return net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull(); }
        @Override public String accessToken() { return net.minecraft.client.MinecraftClient.getInstance().getSession().getAccessToken(); }
        @Override public String name() { return net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername(); }
        // getSessionService()가 1.21.9에서 getApiServices().sessionService()로 옮겨갔다
        @Override public void joinServer(java.util.UUID id, String accessToken, String serverId) throws Exception {
            net.minecraft.client.MinecraftClient.getInstance().getApiServices().sessionService().joinServer(id, accessToken, serverId);
        }
        *///?}
        //? if <1.21.9 {
        @Override public java.util.UUID uuid() { return net.minecraft.client.MinecraftClient.getInstance().getSession().getUuidOrNull(); }
        @Override public String accessToken() { return net.minecraft.client.MinecraftClient.getInstance().getSession().getAccessToken(); }
        @Override public String name() { return net.minecraft.client.MinecraftClient.getInstance().getSession().getUsername(); }
        @Override public void joinServer(java.util.UUID id, String accessToken, String serverId) throws Exception {
            net.minecraft.client.MinecraftClient.getInstance().getSessionService().joinServer(id, accessToken, serverId);
        }
        //?}
    };

    @Override public kfc.udp.core.auth.McSession session() { return SESSION; }
    @Override public void hideChat(String uuid, boolean hide) { ChatHideSync.apply(uuid, hide); }
    @Override public String activeRoomCode() { return kfc.udp.core.room.HostRoom.activeRoomCode(); }
    @Override public kfc.udp.core.chat.Proof captureChatProof(Object message, Object profile) { return kfc.udp.client.chatguard.ChatProof.capture(message, profile); }
    @Override public com.google.gson.JsonArray captureSigns() { return kfc.udp.client.hostlog.SignSnapshot.capture(); }
    @Override public com.google.gson.JsonArray captureBooks() { return kfc.udp.client.hostlog.BookSnapshot.capture(); }

    // ── 게임 스레드·채팅창·접속 세션·접속자 목록 — 버전마다 갈리는 접근은 여기에만 둔다 ──
    //? if >=26.2 {
    /*@Override public void toast(String titleKey, String bodyKey, Object... bodyArgs) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.client.gui.components.toasts.SystemToast.add(mc.gui.toastManager(), net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                net.minecraft.network.chat.Component.translatable(titleKey), net.minecraft.network.chat.Component.translatable(bodyKey, bodyArgs));
    }
    *///?}
    //? if >=26.1 <26.2 {
    /*@Override public void toast(String titleKey, String bodyKey, Object... bodyArgs) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.client.gui.components.toasts.SystemToast.add(mc.getToastManager(), net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                net.minecraft.network.chat.Component.translatable(titleKey), net.minecraft.network.chat.Component.translatable(bodyKey, bodyArgs));
    }
    *///?}
    //? if <26.1 {
    @Override public void toast(String titleKey, String bodyKey, Object... bodyArgs) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        net.minecraft.client.toast.SystemToast.add(mc.getToastManager(), net.minecraft.client.toast.SystemToast.Type.PERIODIC_NOTIFICATION,
                net.minecraft.text.Text.translatable(titleKey), net.minecraft.text.Text.translatable(bodyKey, bodyArgs));
    }
    //?}

    //? if >=26.1 {
    /*@Override public void runOnGameThread(Runnable r) { net.minecraft.client.Minecraft.getInstance().execute(r); }

    @Override public void tellLocal(String key, Object... args) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(key, args));
        });
    }

    @Override public Object currentSession() { return net.minecraft.client.Minecraft.getInstance().getConnection(); }

    @Override public java.util.List<kfc.udp.core.moderation.BanList.BannedEntry> onlinePlayers() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.getConnection() == null || mc.player == null) return java.util.List.of();
        java.util.UUID me = mc.player.getUUID();
        return mc.getConnection().getOnlinePlayers().stream()
                .map(info -> info.getProfile())
                .filter(p -> !P2PBanManager.profileId(p).equals(me))
                .map(p -> new kfc.udp.core.moderation.BanList.BannedEntry(P2PBanManager.profileId(p).toString(), P2PBanManager.profileName(p)))
                .sorted(java.util.Comparator.comparing(kfc.udp.core.moderation.BanList.BannedEntry::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
    *///?} else {
    @Override public void runOnGameThread(Runnable r) { net.minecraft.client.MinecraftClient.getInstance().execute(r); }

    @Override public void tellLocal(String key, Object... args) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendMessage(net.minecraft.text.Text.translatable(key, args), false);
        });
    }

    @Override public Object currentSession() { return net.minecraft.client.MinecraftClient.getInstance().getNetworkHandler(); }

    @Override public java.util.List<kfc.udp.core.moderation.BanList.BannedEntry> onlinePlayers() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null || mc.player == null) return java.util.List.of();
        java.util.UUID me = mc.player.getUuid();
        return mc.getNetworkHandler().getPlayerList().stream()
                .map(entry -> entry.getProfile())
                .filter(p -> !P2PBanManager.profileId(p).equals(me))
                .map(p -> new kfc.udp.core.moderation.BanList.BannedEntry(P2PBanManager.profileId(p).toString(), P2PBanManager.profileName(p)))
                .sorted(java.util.Comparator.comparing(kfc.udp.core.moderation.BanList.BannedEntry::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
    //?}

    @Override public void onLatestVersionHint(String latest) { kfc.udp.client.update.UpdateNotifier.hintVersion(latest); }
    @Override public String clientInfo() { return info(); }
    @Override public HostHooks hostHooks() { return HOOKS; }
    @Override public PublicRoomEnv publicRoom() { return PUBLIC; }

    @Override public void onSessionStart() { kfc.udp.core.room.Roles.refreshAsync(); }
    @Override public void onRoomBusyWait(int waitSec, int maxSec) { kfc.udp.client.room.HostCallbacks.onRoomBusyWait(waitSec, maxSec); }
    @Override public void onReject(String code) {
        if (code.startsWith("need-consent-")) { // 이 PC 의 기록을 지워, 두 화면에 들어갈 때 동의서가 다시 뜬다
            kfc.udp.core.consent.ConsentStore.forget("host");
            kfc.udp.core.consent.ConsentStore.forget("join");
        }
    }

    /** 서버 접속 기록용 버전 정보 — 모드·마크 버전·자바·jar 해시(관리 화면에서 어떤 버전이 쓰이는지 보려고). */
    static String info() {
        return "v=" + enc(P2PConfig.MOD_VERSION)
                + "&mc=" + enc(P2PConfig.MC_VERSION)
                + "&j=" + enc(Runtime.version().toString())
                + "&jf=" + (JreGuard.isFixed() ? 1 : 0) // CVE 수정 여부(JreGuard) — 서버는 이게 1이면 j= 버전 표를 보지 않는다
                + "&b=" + BuildProof.sha256(); // 내 jar 해시 — 공식 빌드 대조용 신호(BuildProof)
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
}
