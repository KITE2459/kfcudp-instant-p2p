package kfc.udp.client.chatguard;

import kfc.udp.client.moderation.P2PBanManager;

import java.io.ByteArrayOutputStream;
import java.util.Base64;

/**
 * 받은 플레이어 채팅의 <b>마인크래프트 서명 증거</b>를 뽑는다 — 신고 때 서버가 "그 사람이 정말 이 말을 했다"를 방장 없이 확인하게 한다
 * (서버 쪽은 proofs.go). 서명된 바이트는 게임 자신의 {@code SignedMessage.update} 가 만든 것을 그대로 쓴다 — 우리가 모양을 흉내 내지 않으니
 * 버전이 바뀌어도 어긋나지 않는다. 같이 보내는 것은 서명, 그리고 보낸 사람의 세션 공개 키와 그 키에 대한 Mojang 의 서명이다.
 * <p>
 * 서명 자체가 없는 플레이어 채팅(서명을 강제하지 않는 방)은 {@link #UNSIGNED} 로 돌려준다 — 접속자 모드가 이걸 서버에 알린다(관리자 신호).
 * 버전마다 클래스 이름이 달라 게임 타입은 이 클래스 안에만 둔다(받는 쪽은 Object).
 */
public final class ChatProof {

    /** 서버로 보내는 값 — 전부 base64, 만료는 epoch ms. */
    public record Proof(String signed, String sig, String key, String ksig, long kexp) {}

    /** 서명이 있어야 할 플레이어 채팅인데 서명이 없다. */
    public static final Proof UNSIGNED = new Proof(null, null, null, null, 0);

    private ChatProof() {}

    private static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }

    /**
     * @return 서명 증거, 서명 없는 플레이어 채팅이면 {@link #UNSIGNED}, 플레이어 채팅이 아니거나 증거를 못 만들면 null
     */
    public static Proof capture(Object signedMessage, Object sender) {
        try {
            return capture0(signedMessage, sender);
        } catch (Throwable t) { // 게임 내부 구조가 예상과 다르면 증거만 포기한다 — 채팅 기록은 계속 쓴다
            return null;
        }
    }

    //? if >=26.1 {
    /*private static Proof capture0(Object signedMessage, Object senderObj) throws Exception {
        if (!(signedMessage instanceof net.minecraft.network.chat.PlayerChatMessage m) || !(senderObj instanceof com.mojang.authlib.GameProfile gp)) return null;
        if (m.isSystem()) return null; // 보낸 사람이 없는 메시지
        if (!m.hasSignature()) return UNSIGNED;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.getConnection() == null) return null;
        net.minecraft.client.multiplayer.PlayerInfo info = mc.getConnection().getPlayerInfo(P2PBanManager.profileId(gp));
        net.minecraft.network.chat.RemoteChatSession session = info == null ? null : info.getChatSession();
        if (session == null || !session.sessionId().equals(m.link().sessionId())) return null;
        net.minecraft.world.entity.player.ProfilePublicKey.Data d = session.profilePublicKey().data();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        net.minecraft.network.chat.PlayerChatMessage.updateSignature(bs -> out.write(bs, 0, bs.length), m.link(), m.signedBody());
        return new Proof(b64(out.toByteArray()), b64(m.signature().bytes()), b64(d.key().getEncoded()), b64(d.keySignature()),
                d.expiresAt().toEpochMilli());
    }
    *///?} else {
    private static Proof capture0(Object signedMessage, Object senderObj) throws Exception {
        if (!(signedMessage instanceof net.minecraft.network.message.SignedMessage m) || !(senderObj instanceof com.mojang.authlib.GameProfile gp)) return null;
        if (m.isSenderMissing()) return null; // 보낸 사람이 없는 메시지
        if (!m.hasSignature()) return UNSIGNED;
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) return null;
        net.minecraft.client.network.PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(P2PBanManager.profileId(gp));
        net.minecraft.network.encryption.PublicPlayerSession session = entry == null ? null : entry.getSession();
        if (session == null || !session.sessionId().equals(m.link().sessionId())) return null;
        net.minecraft.network.encryption.PlayerPublicKey.PublicKeyData d = session.publicKeyData().data();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        net.minecraft.network.message.SignedMessage.update(bs -> out.write(bs, 0, bs.length), m.link(), m.signedBody());
        return new Proof(b64(out.toByteArray()), b64(m.signature().data()), b64(d.key().getEncoded()), b64(d.keySignature()),
                d.expiresAt().toEpochMilli());
    }
    //?}
}
