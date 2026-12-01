package kfc.udp.client.mixin.routing;

//? if >=26.1 {
/*import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.text.Text;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 접속 화면의 상태 글자("서버에 연결하는 중…")를 바꾼다 — 방 입장 대기 중에 그 사실과 몇 번째 대기인지를 보여 준다
 * (kfc.udp.client.room.HostCallbacks.onRoomBusyWait). 바닐라는 터널(로컬 포트)에 붙은 뒤 방장 쪽 답이 올 때까지 이 글자를 다시 바꾸지 않는다.
 * 필드명은 전 버전에서 status라 분기는 타입 이름뿐이다.
 */
@Mixin(ConnectScreen.class)
public interface ConnectScreenAccessor {
    //? if >=26.1 {
    /*@Accessor("status")
    void kfcudp$setStatus(Component status);
    *///?} else {
    @Accessor("status")
    void kfcudp$setStatus(Text status);
    //?}
}
