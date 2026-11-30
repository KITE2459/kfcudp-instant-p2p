// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.fabric.api.client.message.v1;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;

import java.time.Instant;

public final class ClientReceiveMessageEvents {
    public static final Event<AllowChat> ALLOW_CHAT = new Event<>();
    public static final Event<Chat> CHAT = new Event<>();
    public static final Event<Game> GAME = new Event<>();

    private ClientReceiveMessageEvents() {}

    public interface AllowChat { boolean allowReceiveChatMessage(Component message, PlayerChatMessage signedMessage, GameProfile sender, ChatType.Bound params, Instant receptionTimestamp); }

    public interface Chat { void onReceiveChatMessage(Component message, PlayerChatMessage signedMessage, GameProfile sender, ChatType.Bound params, Instant receptionTimestamp); }

    public interface Game { void onReceiveGameMessage(Component message, boolean overlay); }
}
