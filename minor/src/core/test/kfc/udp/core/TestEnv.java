package kfc.udp.core;

import kfc.udp.core.quic.HostHooks;

/** 테스트용 최소 환경 — 게임·서버 없이 core 클래스를 돌린다. 쓰이지 않는 것은 null. */
public final class TestEnv implements CoreEnv {
    /** 한 번만 설치한다. */
    public static void install() {
        if (!Core.installed()) Core.install(new TestEnv());
    }

    @Override public String modVersion() { return "1.7.5"; }
    @Override public String mcVersion() { return "26.3"; }
    @Override public String signalingUrl() { return "wss://example.invalid"; }
    @Override public String signalingHttpUrl() { return "https://example.invalid"; }
    @Override public String stunUrl() { return "stun:example.invalid:3490"; }
    @Override public String turnUrl() { return "turn:example.invalid:3490"; }
    @Override public boolean relayOnly() { return false; }
    @Override public AuthProvider auth() { return null; }
    @Override public String t(String key) { return key; }
    @Override public String clientInfo() { return ""; }
    @Override public HostHooks hostHooks() { return null; }
    @Override public PublicRoomEnv publicRoom() { return null; }
}
