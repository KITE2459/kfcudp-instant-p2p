package kfc.udp.core.chat;

/** 채팅 한 줄의 마인크래프트 서명 증거 — 서버로 보내는 값, 전부 base64, 만료는 epoch ms. */
public record Proof(String signed, String sig, String key, String ksig, long kexp) {
    /** 서명이 있어야 할 플레이어 채팅인데 서명이 없다. */
    public static final Proof UNSIGNED = new Proof(null, null, null, null, 0);
}
