package kfc.udp.client.mixin.ui;

//? if >=26.1 {
/*import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
*///?} else {
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 멀티플레이 화면의 바닐라 제목을 지우는 데 쓴다 — 그 자리에 [커스텀 방 | 서버 목록] 탭 줄이 들어간다
 * (KfcudpClient의 멀티플레이 화면 처리, gui.MultiplayerTabs 참고). 1.21.8 이하는 render가 title 필드를
 * 직접 그려서 필드를 빈 글자로 바꿔야 한다. 필드명은 전 버전에서 title이라 분기는 타입 이름뿐이다.
 */
@Mixin(Screen.class)
public interface ScreenTitleAccessor {
    //? if >=26.1 {
    /*@Mutable
    @Accessor("title")
    void kfcudp$setTitle(Component title);
    *///?} else {
    @Mutable
    @Accessor("title")
    void kfcudp$setTitle(Text title);
    //?}
}
