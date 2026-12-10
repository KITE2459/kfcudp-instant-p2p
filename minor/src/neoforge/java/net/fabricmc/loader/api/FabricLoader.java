// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.loader.api;

import kfc.udp.nfmerged.Compat;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public interface FabricLoader {
    static FabricLoader getInstance() { return Impl.INSTANCE; }

    boolean isDevelopmentEnvironment();

    EnvType getEnvironmentType();

    Path getConfigDir();

    /** NeoForge 의 모드 ID 에는 하이픈을 못 쓴다 — 공유 코드가 부르는 "instant-p2p" 는 "instant_p2p" 로 바꿔 찾는다(에셋 이름공간은 그대로 instant-p2p). */
    Optional<ModContainer> getModContainer(String fabricId);

    final class Impl implements FabricLoader {
        static final FabricLoader INSTANCE = new Impl();

        @Override public boolean isDevelopmentEnvironment() { return !Compat.isProduction(); }

        @Override public EnvType getEnvironmentType() { return Compat.isClient() ? EnvType.CLIENT : EnvType.SERVER; }

        @Override public Path getConfigDir() { return FMLPaths.CONFIGDIR.get(); }

        @Override public Optional<ModContainer> getModContainer(String fabricId) {
            String id = fabricId.replace('-', '_');
            return ModList.get().getModContainerById(id).map(c -> {
                var file = ModList.get().getModFileById(id);
                String version = c.getModInfo().getVersion().toString();
                List<Path> paths = file == null ? List.of() : List.of(file.getFile().getFilePath());
                return (ModContainer) new ModContainer() {
                    @Override public ModMetadata getMetadata() { return () -> () -> version; }

                    @Override public ModOrigin getOrigin() { return () -> paths; }
                };
            });
        }
    }
}
