package kfc.udp.client.room;

import kfc.udp.core.room.PublicRoomBrowser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ViaFabricPlus 의 대상 버전을 들어가려는 방의 마인크래프트 버전으로 맞춘다 — 이번 접속 동안만(끊기면 사용자가 골라 둔 값으로 돌아간다).
 * ViaFabricPlus 는 선택 모드라 컴파일 의존 없이 리플렉션으로 부른다. 4.1.5·4.4.15·4.5.6 은 getImpl(), 5.x 는 api().protocolTranslation() 이다.
 */
final class ViaBridge {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-via");

    private ViaBridge() {}

    static void target(String roomVersion) {
        if (!PublicRoomBrowser.translates || roomVersion == null || roomVersion.isBlank()) return;
        int protocol = PublicRoomBrowser.protocolOf(roomVersion);
        String mcVersion = roomVersion.split("[/+]", 2)[0];
        try {
            Class<?> version = Class.forName("com.viaversion.viaversion.api.protocol.version.ProtocolVersion");
            Object target = protocol > 0 ? version.getMethod("getProtocol", int.class).invoke(null, protocol)
                    : version.getMethod("getClosest", String.class).invoke(null, mcVersion);
            if (target == null) {
                LOG.warn("[via] 모르는 버전 {} — ViaFabricPlus 설정을 그대로 둔다", mcVersion);
                return;
            }
            Class<?> via = Class.forName("com.viaversion.viafabricplus.ViaFabricPlus");
            Object holder;
            Class<?> type;
            try { // 5.x
                Object api = via.getMethod("api").invoke(null);
                holder = Class.forName("com.viaversion.viafabricplus.api.ViaFabricPlusAPI").getMethod("protocolTranslation").invoke(api);
                type = Class.forName("com.viaversion.viafabricplus.api.protocoltranslator.ProtocolTranslation");
            } catch (NoSuchMethodException e) { // 4.x
                holder = via.getMethod("getImpl").invoke(null);
                type = Class.forName("com.viaversion.viafabricplus.api.ViaFabricPlusBase");
            }
            type.getMethod("setTargetVersion", version, boolean.class).invoke(holder, target, true);
            LOG.info("[via] 이번 접속의 대상 버전 {}", mcVersion);
        } catch (ReflectiveOperationException | LinkageError e) {
            LOG.warn("[via] ViaFabricPlus 대상 버전을 맞추지 못했다: {}", e.toString());
        }
    }
}
