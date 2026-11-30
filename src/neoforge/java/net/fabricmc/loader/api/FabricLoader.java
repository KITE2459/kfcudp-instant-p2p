// NeoForge 호환 계층 — 같은 이름의 Fabric API/Loader 클래스를 NeoForge 이벤트로 이어 준다(공유 코드를 고치지 않으려고). 통합 jar 에서는 이름을 옮겨 Fabric 과 겹치지 않게 한다.
package net.fabricmc.loader.api;

import net.fabricmc.api.EnvType;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class FabricLoader {
    private static final FabricLoader INSTANCE = new FabricLoader();

    public static FabricLoader getInstance() { return INSTANCE; }

    public boolean isDevelopmentEnvironment() { return !FMLEnvironment.isProduction(); }

    public EnvType getEnvironmentType() { return FMLEnvironment.getDist().isClient() ? EnvType.CLIENT : EnvType.SERVER; }

    public Path getConfigDir() { return FMLPaths.CONFIGDIR.get(); }

    /** NeoForge 의 모드 ID 에는 하이픈을 못 쓴다 — 공유 코드가 부르는 "instant-p2p" 는 "instant_p2p" 로 바꿔 찾는다(에셋 이름공간은 그대로 instant-p2p). */
    public Optional<ModContainer> getModContainer(String fabricId) {
        String id = fabricId.replace('-', '_');
        return ModList.get().getModContainerById(id).map(c -> {
            var file = ModList.get().getModFileById(id);
            return new ModContainer(c.getModInfo().getVersion().toString(), file == null ? List.of() : List.of(file.getFile().getFilePath()));
        });
    }

    public static final class ModContainer {
        private final String version;
        private final List<Path> paths;

        ModContainer(String version, List<Path> paths) { this.version = version; this.paths = paths; }

        public Metadata getMetadata() { return new Metadata(version); }

        public Origin getOrigin() { return new Origin(paths); }
    }

    public static final class Metadata {
        private final String version;

        Metadata(String version) { this.version = version; }

        public Version getVersion() { return new Version(version); }
    }

    public static final class Version {
        private final String s;

        Version(String s) { this.s = s; }

        public String getFriendlyString() { return s; }
    }

    public static final class Origin {
        private final List<Path> paths;

        Origin(List<Path> paths) { this.paths = paths; }

        public List<Path> getPaths() { return paths; }
    }
}
