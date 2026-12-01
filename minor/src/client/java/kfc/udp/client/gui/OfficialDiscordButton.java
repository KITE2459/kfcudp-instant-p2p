package kfc.udp.client.gui;

//? if >=26.1 {
/*import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
*///?} else {
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.Screen;
//?}

/**
 * 공식 디스코드 — 초대 링크를 한곳에 두고 바닐라 링크 확인 창을 거쳐 연다. 디스코드 연동 화면(DiscordLinkScreen)의 [공식 디스코드 열기]가
 * {@link #open}을 쓰고, 방 목록의 [디스코드 연동] 버튼 그림도 {@link #SPRITE}를 쓴다. (타이틀 화면의 디스코드 아이콘은 2026-11-23 에 뺐다.)
 * <p>
 * 그림은 assets/instant-p2p/textures/gui/sprites/discord.png — 디스코드 공식 Symbol(White, discord.com/branding)을 비율 그대로 64x64 에 맞춘 것이다.
 * 브랜드 가이드가 로고의 색·모양을 바꾸지 말라고 하므로 고칠 때도 공식 파일에서 다시 만든다(원본은 저장소 밖 server/local).
 */
public final class OfficialDiscordButton {

    /** 공식 디스코드 초대 링크(운영 결정 2026-11-15, 약관의 문의처와 같은 링크). */
    public static final String URL = "https://discord.gg/3JT2YMTAPb";
    public static final String SPRITE = "discord";

    private OfficialDiscordButton() {}

    //? if >=26.1 {
    /*public static void open(Screen parent) {
        ConfirmLinkScreen.confirmLinkNow(parent, java.net.URI.create(URL));
    }
    *///?} else {
    public static void open(Screen parent) {
        ConfirmLinkScreen.open(parent, java.net.URI.create(URL));
    }
    //?}
}
