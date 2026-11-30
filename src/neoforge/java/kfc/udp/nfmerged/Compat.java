// NeoForge 판마다 다른 로더 호출을 한곳에 모은다. 통합 jar 에는 이 클래스가 한 벌뿐이라(묶음 옮기기에서 빠지는 패키지) 어느 NeoForge 판에서든 돌아야 한다 —
// FML 의 정적 API 가 1.21.9 부터 바뀌었으므로(FMLEnvironment.dist/production 필드·FMLLoader.versionInfo() → getDist()/isProduction()/FMLLoader.getCurrent()) 컴파일 때 고정하지 않고 리플렉션으로 새 방식을 먼저, 옛 방식을 다음으로 시도한다.
package kfc.udp.nfmerged;

import java.lang.reflect.Method;

public final class Compat {
    private static final String ENV = "net.neoforged.fml.loading.FMLEnvironment";
    private static final String LOADER = "net.neoforged.fml.loading.FMLLoader";

    private Compat() {}

    private static Object invokeStatic(String cls, String method) throws ReflectiveOperationException {
        return Class.forName(cls).getMethod(method).invoke(null);
    }

    private static Object staticField(String cls, String field) throws ReflectiveOperationException {
        return Class.forName(cls).getField(field).get(null);
    }

    /** FMLLoader.getCurrent() — 새 판에서만 있다. 없으면 null. */
    private static Object currentLoader() {
        try {
            return invokeStatic(LOADER, "getCurrent");
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static Object dist() {
        try {
            return invokeStatic(ENV, "getDist");
        } catch (ReflectiveOperationException e) {
            // 옛 판: FMLEnvironment.dist 필드
        }
        try {
            return staticField(ENV, "dist");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("NeoForge 의 실행 쪽(Dist)을 알 수 없다", e);
        }
    }

    public static boolean isClient() {
        return "CLIENT".equals(((Enum<?>) dist()).name());
    }

    public static boolean isProduction() {
        try {
            return (Boolean) invokeStatic(ENV, "isProduction");
        } catch (ReflectiveOperationException e) {
            // 옛 판: FMLEnvironment.production 필드
        }
        try {
            return (Boolean) staticField(ENV, "production");
        } catch (ReflectiveOperationException e) {
            return true; // 모르면 배포 환경으로 본다
        }
    }

    public static String mcVersion() {
        try {
            Object loader = currentLoader();
            Object info = loader != null ? loader.getClass().getMethod("getVersionInfo").invoke(loader) : invokeStatic(LOADER, "versionInfo");
            Method m = info.getClass().getMethod("mcVersion");
            return (String) m.invoke(info);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("마인크래프트 버전을 알 수 없다", e);
        }
    }
}
