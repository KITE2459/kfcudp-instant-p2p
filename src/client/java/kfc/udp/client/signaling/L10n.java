package kfc.udp.client.signaling;

/**
 * 클라이언트 쪽에서 문자열이 필요할 때(예외 메시지처럼 Text 가 아니라 String 으로 흘러가는 것) 현재 게임 언어의 번역을 읽는다.
 * 키가 없으면 키 그대로 돌려준다. 접속 실패 사유를 한국어로 박아 두면 영어 사용자에게도 한국어가 나와서 이걸로 바꿨다.
 */
public final class L10n {
    private L10n() {}

    public static String t(String key) {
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
}
