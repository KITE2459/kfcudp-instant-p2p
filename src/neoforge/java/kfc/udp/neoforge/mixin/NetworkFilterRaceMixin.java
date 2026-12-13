package kfc.udp.neoforge.mixin;

//? if >=26.4 {
/*import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.Connection;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * NeoForge 26.4(26.4.0.25-beta)에서 Fabric 접속자가 "Network Protocol Error" 로 끊긴 것을 막는다: 서버 스레드(구성 끝)와 네트워크 스레드가 같은 연결의
 * 필터를 동시에 지우고 끼우면 {@code Duplicate handler name: neoforge:vanilla_filter} 가 난다. 한 번에 한 스레드만 들어가게 한다.
 */
@Pseudo
@Mixin(targets = "net.neoforged.neoforge.network.filters.NetworkFilters", remap = false)
public abstract class NetworkFilterRaceMixin {
    //? if >=26.4 {
    /*@WrapMethod(method = "injectIfNecessary")
    private static synchronized void kfcudp$oneAtATime(Connection connection, Operation<Void> original) {
        original.call(connection);
    }
    *///?}
}
