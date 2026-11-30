// 통합 jar 의 NeoForge 쪽 "지금 마크 버전에 맞는 묶음" 고르기 — 이 패키지(kfc.udp.nfmerged)는 묶음 옮기기에서 빠지는 한 벌짜리 코드다(tools/MergeJars.java).
package kfc.udp.nfmerged;

import net.neoforged.fml.loading.FMLLoader;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public final class NeoVariants {
    private static volatile Properties props;
    private static volatile String group;

    private NeoVariants() {}

    private static Properties props() {
        Properties p = props;
        if (p != null) return p;
        p = new Properties();
        try (InputStream in = NeoVariants.class.getClassLoader().getResourceAsStream("instant-p2p-variants.properties")) {
            if (in != null) p.load(in);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return props = p;
    }

    /** 이 마크 버전의 묶음 이름(예: n0). 버전별 개발 빌드(통합 jar 가 아님)에는 목록이 없어 null — 옮기지 않은 이름을 쓴다. */
    public static String group() {
        String g = group;
        if (g != null) return g;
        Properties p = props();
        if (p.isEmpty()) return null;
        String mc = FMLLoader.getCurrent().getVersionInfo().mcVersion();
        g = p.getProperty("neo." + mc);
        if (g == null) throw new IllegalStateException("instant-p2p 가 지원하지 않는 마인크래프트(NeoForge) 버전: " + mc);
        return group = g;
    }

    /** 믹스인 설정 패키지(예: kfc.udp.n0.client.mixin)에 딸린 믹스인 이름들 — 양쪽 환경 것 + 이 환경 전용 것. */
    static List<String> mixins(String pkg) {
        Properties p = props();
        boolean client = FMLLoader.getCurrent().getDist().isClient();
        List<String> out = new ArrayList<>();
        add(out, p.getProperty("pkg." + pkg + ".mixins", ""));
        add(out, p.getProperty("pkg." + pkg + (client ? ".client" : ".server"), ""));
        return out;
    }

    private static void add(List<String> out, String csv) {
        for (String m : csv.split(",")) if (!m.isBlank()) out.add(m.trim());
    }
}
