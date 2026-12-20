import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;

/**
 * 버전별 jar 들(1.21.x·26.x 전부)을 한 jar 로 합친다.
 * <p>
 * 버전마다 같은 클래스 이름에 다른 코드가 들어 있으므로(Stonecutter 분기), 컴파일 결과가 같은 버전끼리
 * 묶음(g0, g1, …)으로 모은 뒤 묶음마다 패키지를 옮겨 담는다:
 * <pre>
 *   kfc/udp/client/mixin/**  →  kfc/udp/mixins/gN/**   (믹스인 — 묶음마다 설정·refmap 하나씩)
 *   kfc/udp/**               →  kfc/udp/gN/**           (나머지)
 *   kfc/udp/merged/**        →  그대로                    (런타임에 묶음을 고르는 코드, 한 벌)
 * </pre>
 * 번들된 라이브러리(kwik 등)·에셋은 한 벌만 넣는다. 어느 버전이 어느 묶음인지는
 * instant-p2p-variants.properties 에 적고, kfc.udp.merged.Variants 가 그걸 읽는다.
 *
 * 사용: java -cp asm.jar:asm-commons.jar MergeJars.java out.jar 1.21=a.jar 1.21.1=b.jar ... neo:26.3=neoforge-26.3.jar ... +paper.jar +velocity.jar
 * (neo:<버전>=… 은 NeoForge 노드 jar — Fabric 묶음과 같은 방식으로 n0, n1… 묶음이 되고, 설명 파일 META-INF/neoforge.mods.toml 이 더해진다)
 * (+ 로 시작하는 것은 Paper·Velocity 플러그인 jar — 설명 파일과 코드를 그대로 얹어 jar 하나가 Fabric·Paper·Velocity 에서 모두 로드되게 한다)
 */
public class MergeJars {
    static final String MIXIN_JSON = "instant-p2p.client.mixins.json";
    /** 공통(main) 소스의 믹스인 설정 — 클라이언트 내장 서버와 전용 서버가 같이 쓴다(client 설정과 따로 로드된다). */
    static final String COMMON_JSON = "instant-p2p.common.mixins.json";

    /**
     * 빌드 노드 없이 기존 노드의 코드를 그대로 받는 Fabric 버전(새 버전 → 노드 버전). 아직 정식판이 없는 핫픽스를 미리 열어 둔다 —
     * 정식 출시되면 실제 jar 로 로드를 확인하고 노드를 만든다(코드가 같으면 같은 묶음이 되어 jar 는 커지지 않는다. 26.4.1 이 그랬다).
     * 26.4.1-rc.1 은 Fabric 이 부르는 후보판 이름.
     */
    static final Map<String, String> ALIASES = Map.of("26.4.1-rc.1", "26.4.1");

    record Variant(String mc, Map<String, byte[]> entries, String mixinJson, String refmapName, String commonJson, String commonRefmap) {}

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        List<Variant> variants = new ArrayList<>();
        List<Variant> neos = new ArrayList<>(); // NeoForge 노드 jar 들(26.x)
        List<Path> extras = new ArrayList<>(); // +경로 — Paper·Velocity 플러그인 jar(코어·설명 파일 포함)
        for (int i = 1; i < args.length; i++) {
            if (args[i].startsWith("+")) { extras.add(Path.of(args[i].substring(1))); continue; }
            if (args[i].startsWith("neo:")) { // neo:<마크 버전>=<NeoForge 노드 jar> — NeoForge 쪽 묶음 재료
                String[] nv = args[i].substring(4).split("=", 2);
                neos.add(new Variant(nv[0], read(Path.of(nv[1])), null, null, null, null));
                continue;
            }
            String[] kv = args[i].split("=", 2);
            Map<String, byte[]> e = read(Path.of(kv[1]));
            String mj = new String(e.get(MIXIN_JSON), StandardCharsets.UTF_8);
            String cj = new String(e.get(COMMON_JSON), StandardCharsets.UTF_8);
            variants.add(new Variant(kv[0], e, mj, field(mj, "refmap"), cj, field(cj, "refmap")));
        }

        // 묶음: 우리 클래스 + 믹스인 목록 + refmap 이 같으면 같은 묶음
        Map<String, List<Variant>> groups = new LinkedHashMap<>();
        for (Variant v : variants) groups.computeIfAbsent(groupKey(v), k -> new ArrayList<>()).add(v);

        Map<String, byte[]> merged = new TreeMap<>();
        Properties map = new Properties();
        List<String> configs = new ArrayList<>();
        List<String> commonConfigs = new ArrayList<>();
        List<String> neoConfigs = new ArrayList<>();
        int n = 0;
        for (List<Variant> members : groups.values()) {
            String g = "g" + n++;
            Variant v = members.get(0);
            for (Variant m : members) {
                map.setProperty(m.mc(), g);
                ALIASES.forEach((alias, node) -> { if (node.equals(m.mc())) map.setProperty(alias, g); });
            }
            map.setProperty(g + ".mixins", String.join(",", list(v.mixinJson(), "client")));
            map.setProperty(g + ".common", String.join(",", list(v.commonJson(), "mixins")));   // 양쪽(클라이언트·전용 서버)에서 로드
            map.setProperty(g + ".server", String.join(",", list(v.commonJson(), "server")));   // 전용 서버에서만 로드

            Remapper r = new Remapper() {
                @Override public String map(String name) { return relocate(name, g); }
            };
            for (var e : v.entries().entrySet()) {
                String name = e.getKey();
                if (!ours(name)) continue;
                ClassReader cr = new ClassReader(e.getValue());
                ClassWriter cw = new ClassWriter(0);
                // NeoForge 는 jar 안의 모든 클래스를 훑는데 옛 판은 Java 22 이상 클래스 파일에서 멈춘다 — Fabric 26.x 묶음(Java 25)도 버전 표시를 21 로 낮춘다
                ClassVisitor lower = new ClassVisitor(Opcodes.ASM9, cw) {
                    @Override public void visit(int version, int access, String name, String sig, String sup, String[] itf) {
                        super.visit((version & 0xFFFF) > Opcodes.V21 ? Opcodes.V21 : version, access, name, sig, sup, itf);
                    }
                };
                cr.accept(new ClassRemapper(lower, r), 0);
                merged.put(relocate(name.substring(0, name.length() - ".class".length()), g) + ".class", cw.toByteArray());
            }

            // 묶음 믹스인 설정: 목록은 비우고 플러그인이 고른다(MixinSelect). refmap 은 키(믹스인 이름)만 옮긴다.
            String cfg = "instant-p2p." + g + ".mixins.json";
            String json = v.mixinJson()
                    .replace("\"kfc.udp.client.mixin\"", "\"kfc.udp.mixins." + g + "\"")
                    .replaceFirst("\"client\"\\s*:\\s*\\[[^\\]]*\\]", "\"client\": [], \"plugin\": \"kfc.udp.merged.MixinSelect\"");
            if (v.refmapName() != null) {
                String refName = "instant-p2p-" + g + "-refmap.json";
                String ref = new String(v.entries().get(v.refmapName()), StandardCharsets.UTF_8)
                        .replace("kfc/udp/client/mixin/", "kfc/udp/mixins/" + g + "/");
                merged.put(refName, ref.getBytes(StandardCharsets.UTF_8));
                json = json.replace("\"" + v.refmapName() + "\"", "\"" + refName + "\"");
            }
            merged.put(cfg, json.getBytes(StandardCharsets.UTF_8));
            configs.add(cfg);

            // 공통 믹스인 설정 — 같은 방식(목록은 비우고 MixinSelectCommon 이 환경에 맞게 고른다). 클래스는 kfc/udp/mixins/gN/common/ 로 옮겨진다.
            String ccfg = "instant-p2p." + g + ".common.mixins.json";
            String cjson = v.commonJson()
                    .replace("\"kfc.udp.client.mixin.common\"", "\"kfc.udp.mixins." + g + ".common\"")
                    .replaceFirst("\"mixins\"\\s*:\\s*\\[[^\\]]*\\]", "\"mixins\": []")
                    .replaceFirst("\"server\"\\s*:\\s*\\[[^\\]]*\\]", "\"server\": [], \"plugin\": \"kfc.udp.merged.MixinSelectCommon\"");
            if (v.commonRefmap() != null) {
                String refName = "instant-p2p-" + g + "-common-refmap.json";
                String ref = new String(v.entries().get(v.commonRefmap()), StandardCharsets.UTF_8)
                        .replace("kfc/udp/client/mixin/", "kfc/udp/mixins/" + g + "/");
                merged.put(refName, ref.getBytes(StandardCharsets.UTF_8));
                cjson = cjson.replace("\"" + v.commonRefmap() + "\"", "\"" + refName + "\"");
            }
            merged.put(ccfg, cjson.getBytes(StandardCharsets.UTF_8));
            commonConfigs.add(ccfg);
            System.out.println("  " + g + ": " + members.stream().map(Variant::mc).toList());
        }

        // NeoForge 묶음(n0, n1, …) — Fabric 묶음과 같은 방식으로 클래스 이름을 옮기고, Fabric API 호환 클래스(net/fabricmc/**)도 묶음 안으로 옮겨(kfc/udp/nN/compat/**)
        // 진짜 Fabric API 와 이름이 겹치지 않게 한다. 설정 json 은 목록을 비우고 NeoMixinSelect 플러그인이 고른다(목록은 variants.properties 의 pkg.<패키지>.*).
        List<String> neoMcs = new ArrayList<>();
        if (!neos.isEmpty()) {
            Map<String, List<Variant>> neoGroups = new LinkedHashMap<>();
            for (Variant v : neos) neoGroups.computeIfAbsent(neoGroupKey(v), k -> new ArrayList<>()).add(v);
            int nn = 0;
            for (List<Variant> members : neoGroups.values()) {
                String g = "n" + nn++;
                Variant v = members.get(0);
                for (Variant m : members) { map.setProperty("neo." + m.mc(), g); neoMcs.add(m.mc()); }
                Remapper r = new Remapper() {
                    @Override public String map(String name) { return relocateNeo(name, g); }
                };
                for (var e : v.entries().entrySet()) {
                    if (!neoOurs(e.getKey())) continue;
                    ClassReader cr = new ClassReader(e.getValue());
                    ClassWriter cw = new ClassWriter(0);
                    // 옛 NeoForge(1.21.0~1.21.x 일부)의 클래스 스캐너는 Java 22 이상 클래스 파일을 못 읽어 모드를 못 올린다 — 26.x 묶음(Java 25)의 클래스 버전 표시를 21 로 낮춘다
                    // (Java 22~25 의 새 바이트코드 명령은 없어 JVM 25 에서 그대로 돈다)
                    ClassVisitor lower = new ClassVisitor(Opcodes.ASM9, cw) {
                        @Override public void visit(int version, int access, String name, String sig, String sup, String[] itf) {
                            super.visit((version & 0xFFFF) > Opcodes.V21 ? Opcodes.V21 : version, access, name, sig, sup, itf);
                        }
                    };
                    cr.accept(new ClassRemapper(lower, r), 0);
                    merged.put(relocateNeo(e.getKey().substring(0, e.getKey().length() - ".class".length()), g) + ".class", cw.toByteArray());
                }
                for (String kind : List.of("client", "common", "neoforge")) {
                    String src = new String(v.entries().get("instant-p2p." + kind + ".mixins.json"), StandardCharsets.UTF_8);
                    String pkg = field(src, "package");
                    String npkg = "kfc.udp." + g + "." + pkg.substring("kfc.udp.".length());
                    map.setProperty("pkg." + npkg + ".mixins", String.join(",", list(src, "mixins")));
                    map.setProperty("pkg." + npkg + ".client", String.join(",", list(src, "client")));
                    map.setProperty("pkg." + npkg + ".server", String.join(",", list(src, "server")));
                    String out2 = src.replaceFirst("\"package\"\\s*:\\s*\"[^\"]*\"", Matcher.quoteReplacement("\"plugin\": \"kfc.udp.nfmerged.NeoMixinSelect\",\n  \"package\": \"" + npkg + "\""));
                    for (String key : List.of("mixins", "client", "server")) out2 = out2.replaceFirst("\"" + key + "\"\\s*:\\s*\\[[^\\]]*\\]", "\"" + key + "\": []");
                    // 1.21.x 는 Fabric 쪽 refmap(NeoRemap 이 Mojang 이름으로 바꿔 둔 것)이 딸려 온다 — 묶음별 이름으로 옮기고 키(믹스인 클래스 이름)에 묶음을 넣는다
                    String refmap = field(src, "refmap");
                    if (refmap != null && v.entries().get(refmap) != null) {
                        String refName = "instant-p2p-" + g + "-" + kind + "-refmap.json";
                        String ref = new String(v.entries().get(refmap), StandardCharsets.UTF_8).replace("\"kfc/udp/", "\"kfc/udp/" + g + "/");
                        merged.put(refName, ref.getBytes(StandardCharsets.UTF_8));
                        out2 = out2.replace("\"" + refmap + "\"", "\"" + refName + "\"");
                    }
                    String cfg = "instant-p2p." + g + "." + kind + ".mixins.json";
                    merged.put(cfg, out2.getBytes(StandardCharsets.UTF_8));
                    neoConfigs.add(cfg);
                }
                System.out.println("  " + g + " (NeoForge): " + members.stream().map(Variant::mc).toList());
            }
            // 한 벌짜리 코드(@Mod 진입점·묶음 고르기)와 NeoForge 쪽 공유 리소스
            for (Variant v : neos) {
                for (var e : v.entries().entrySet()) {
                    String name = e.getKey();
                    if (name.startsWith("kfc/udp/nfmerged/") && name.endsWith(".class")) { merged.putIfAbsent(name, e.getValue()); continue; }
                    if (neoOurs(name) || name.startsWith("kfc/udp/") || name.startsWith("instant-p2p.") && name.endsWith(".mixins.json") || name.endsWith("refmap.json")
                            || name.equals("META-INF/neoforge.mods.toml") || name.endsWith("module-info.class") || name.equals("META-INF/MANIFEST.MF") || name.endsWith("/")) continue;
                    if (name.startsWith("LICENSE_")) name = "LICENSE";
                    merged.putIfAbsent(name, e.getValue());
                }
            }
            merged.put("META-INF/neoforge.mods.toml", neoModsToml(new String(neos.get(0).entries().get("META-INF/neoforge.mods.toml"), StandardCharsets.UTF_8), neoConfigs, neoMcs).getBytes(StandardCharsets.UTF_8));
        }

        // 공유 항목: 번들 라이브러리·에셋·런타임 선택 코드 — 앞 jar 가 우선이다. 입력은 1.21.x 가 먼저 오므로
        // kfc/udp/merged 는 Java 21 바이트코드가 들어간다(26.x 는 Java 25 라 1.21.x 에서 못 읽는다).
        // kwik 등은 시대마다 바이트가 조금 다르지만(1.21.x 는 Loom remapJar 를 한 번 거친다) 같은 0.11 이다.
        // module-info 는 뺀다 — 클래스패스 jar 에선 쓰이지 않는다.
        Variant first = variants.get(0);
        for (Variant v : variants) {
            for (var e : v.entries().entrySet()) {
                String name = e.getKey();
                if (ours(name) || name.equals(MIXIN_JSON) || name.equals(COMMON_JSON) || name.endsWith("-refmap.json") || name.endsWith("module-info.class")
                        || name.equals("fabric.mod.json") || name.equals("META-INF/MANIFEST.MF") || name.endsWith("/")) continue;
                if (name.startsWith("LICENSE_")) name = "LICENSE"; // 빌드가 버전 이름을 붙인 같은 파일 17벌 → 하나
                byte[] had = merged.putIfAbsent(name, e.getValue());
                if (had != null && name.startsWith("assets/") && !Arrays.equals(had, e.getValue())) {
                    System.out.println("  경고: " + name + " 이 버전마다 다르다(" + v.mc() + ") — 앞 jar 것을 쓴다");
                }
            }
        }
        // Paper·Velocity 플러그인 — 같은 jar 에 설명 파일(plugin.yml·velocity-plugin.json)과 코드를 그대로 얹는다. 각 플랫폼은 자기 설명 파일과 진입점 클래스만
        // 읽는다. 코어는 여기서는 옮기지 않은 이름(kfc/udp/core/…)으로 들어가고, Fabric 쪽 코어는 묶음별로 옮겨진 이름(kfc/udp/gN/core/…)이라 겹치지 않는다.
        // 라이브러리(kwik 등)·에셋은 위에서 이미 한 벌이 들어갔으므로 앞의 것을 쓴다.
        for (Path ex : extras) {
            for (var e : read(ex).entrySet()) {
                String name = e.getKey();
                if (name.endsWith("/") || name.endsWith("module-info.class") || name.equals("META-INF/MANIFEST.MF")
                        || name.startsWith("META-INF/") && (name.endsWith(".SF") || name.endsWith(".DSA") || name.endsWith(".RSA"))) continue;
                if (name.endsWith(".class") && name.startsWith("kfc/udp/") && e.getValue()[7] > 65)
                    throw new IllegalStateException(name + " 이 Java 21 바이트코드가 아니다 — Paper·Velocity 는 Java 21 이상이면 돌아야 한다");
                merged.putIfAbsent(name, e.getValue());
            }
        }

        // plugin.yml 의 version 이 따옴표 없는 숫자(1.10)면 YAML 이 1.1 로 읽어 서버가 "모드가 너무 오래됨"으로 공방을 거절한다(1.10 사고) — 막는다
        byte[] py = merged.get("plugin.yml");
        if (py != null && !new String(py, StandardCharsets.UTF_8).matches("(?s).*(^|\\n)version: ['\"][^\\n]+['\"]\\s*(\\n.*)?"))
            throw new IllegalStateException("plugin.yml 의 version 이 따옴표로 감싸여 있지 않다 — 1.10 이 숫자 1.1 로 읽힌다");
        byte[] entry = merged.get("kfc/udp/merged/Entry.class");
        if (entry == null || entry[7] > 65) throw new IllegalStateException("런타임 선택 코드가 Java 21 바이트코드가 아니다 — 1.21.x jar 를 먼저 넘길 것");

        ByteArrayOutputStream props = new ByteArrayOutputStream();
        map.store(props, "instant-p2p: minecraft version -> group");
        merged.put("instant-p2p-variants.properties", props.toByteArray());
        merged.put("fabric.mod.json", fabricModJson(variants, configs, commonConfigs).getBytes(StandardCharsets.UTF_8));

        Manifest mf = new Manifest(new java.io.ByteArrayInputStream(first.entries().get("META-INF/MANIFEST.MF")));
        // 특정 버전·빌드에 묶인 표시는 뺀다(Fabric-Mapping-Namespace 는 개발 환경에서만 쓰인다 — FabricLoaderImpl.setup).
        // Paper 가 이 jar 를 스피곳 매핑으로 보고 다시 변환하지 않게 알린다(NMS 를 안 쓰는 Bukkit API 플러그인이다)
        mf.getMainAttributes().putValue("paperweight-mappings-namespace", "mojang");
        for (String k : List.of("Fabric-Minecraft-Version", "Fabric-Loom-Client-Only-Entries", "Stonecutter-Node-Project", "Stonecutter-Node-Version")) {
            mf.getMainAttributes().remove(new Attributes.Name(k));
        }
        Files.createDirectories(out.toAbsolutePath().getParent());
        try (JarOutputStream jo = new JarOutputStream(Files.newOutputStream(out), mf)) {
            jo.setLevel(java.util.zip.Deflater.BEST_COMPRESSION); // 한 번 만드는 파일이라 느려도 가장 작게
            for (var e : merged.entrySet()) {
                jo.putNextEntry(new ZipEntry(e.getKey()));
                jo.write(e.getKey().endsWith(".class") ? shrinkClass(e.getKey(), e.getValue()) : e.getValue());
                jo.closeEntry();
            }
        }
        recompress7z(out);
        System.out.println("  → " + out + " (" + Files.size(out) / 1024 + "KB, 묶음 " + groups.size() + "개)");
    }

    /**
     * 7-Zip 이 있으면 jar 를 한 번 더 압축한다(Deflate 그대로, 표준 zip — Java·Fabric·NeoForge 가 똑같이 읽는다. 약 2.5% 더 작다).
     * 없거나 실패하면 그대로 둔다. 시간·접근·생성 시각은 빼서 항목 머리가 커지지 않게 하고, META-INF/MANIFEST.MF 를 맨 앞에 둔다.
     * 개발용 빌드처럼 빨리 만들고 싶을 때는 환경변수 KFC_NO_7Z=1. 7z 위치는 SEVENZIP 으로 바꿀 수 있다.
     */
    static void recompress7z(Path jar) {
        if (System.getenv("KFC_NO_7Z") != null) return;
        Path z = Path.of(System.getenv().getOrDefault("SEVENZIP", "C:/Program Files/7-Zip/7z.exe"));
        if (!Files.isRegularFile(z)) return;
        Path tmp = null;
        try {
            tmp = Files.createTempDirectory("mergejars7z");
            List<String> names = new ArrayList<>();
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(jar.toFile())) {
                for (var e : java.util.Collections.list(zf.entries())) if (!e.isDirectory()) names.add(e.getName());
            }
            names.remove("META-INF/MANIFEST.MF");
            Files.write(tmp.resolve("rest.txt"), names, StandardCharsets.UTF_8);
            Path files = tmp.resolve("files");
            run(tmp, z.toString(), "x", "-y", "-bd", "-o" + files, jar.toAbsolutePath().toString());
            Path re = tmp.resolve("re.jar");
            String[] opt = {"-tzip", "-mx=9", "-mm=Deflate", "-mfb=258", "-mpass=15", "-mmt=off", "-mtm=off", "-mtc=off", "-mta=off", "-bd", "-scsUTF-8"};
            List<String> c1 = new ArrayList<>(List.of(z.toString(), "a")); c1.addAll(List.of(opt)); c1.addAll(List.of(re.toString(), "META-INF/MANIFEST.MF"));
            run(files, c1.toArray(new String[0]));
            List<String> c2 = new ArrayList<>(List.of(z.toString(), "a")); c2.addAll(List.of(opt)); c2.addAll(List.of(re.toString(), "@" + tmp.resolve("rest.txt")));
            run(files, c2.toArray(new String[0]));
            if (Files.size(re) < Files.size(jar)) {
                Files.move(re, jar, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                System.out.println("  7-Zip 재압축 → " + Files.size(jar) / 1024 + "KB");
            }
        } catch (Exception e) {
            System.out.println("  7-Zip 재압축 건너뜀: " + e);
        } finally {
            if (tmp != null) try (var w = Files.walk(tmp)) { w.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); } catch (IOException ignored) {}
        }
    }

    private static void run(Path dir, String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (p.waitFor() != 0) throw new IOException("실패: " + cmd[0] + " " + cmd[1]);
    }

    /** 묶음마다 복제되는 클래스(Fabric g·NeoForge n 묶음과 그 믹스인) — 한 벌뿐인 core·kwik·플러그인과 구분한다. */
    static final java.util.regex.Pattern PER_GROUP = java.util.regex.Pattern.compile("^kfc/udp/(?:[gn]\\d+|mixins/[gn]\\d+)/.*");

    /**
     * 클래스 크기를 줄인다. 지역 변수 이름 표(LocalVariableTable·LocalVariableTypeTable)는 어디서나 뺀다 — 디버거용이라 실행에 안 쓰인다
     * (우리 믹스인은 지역 변수를 이름으로 잡지 않고, 잡더라도 표는 대상 마크 클래스의 것이다).
     * 줄 번호(LineNumberTable)는 20벌씩 복제되는 묶음 클래스에서만 뺀다 — core·kwik(전송·시그널링)과 플러그인은 한 벌뿐이라 남겨서 그쪽
     * 버그 제보의 스택 트레이스에는 줄이 나온다. 묶음 클래스도 클래스·메서드 이름은 그대로 나온다.
     */
    static byte[] shrinkClass(String entry, byte[] cls) {
        boolean dropLines = PER_GROUP.matcher(entry).matches() && !entry.contains("mixin"); // Mixin 은 필드 초깃값을 줄 번호로 찾는다 — 지우면 조용히 null 이 된다
        ClassReader cr = new ClassReader(cls);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override public org.objectweb.asm.MethodVisitor visitMethod(int acc, String n, String d, String sig, String[] ex) {
                return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, n, d, sig, ex)) {
                    @Override public void visitLocalVariable(String name, String desc, String sig2, org.objectweb.asm.Label st, org.objectweb.asm.Label en, int idx) { }
                    @Override public void visitLineNumber(int line, org.objectweb.asm.Label start) { if (!dropLines) super.visitLineNumber(line, start); }
                };
            }
        }, 0);
        return cw.toByteArray();
    }

    /** kfc/udp 아래 클래스 중 옮길 것(런타임 선택 코드 kfc/udp/merged 는 제외). */
    static boolean ours(String name) {
        return name.startsWith("kfc/udp/") && !name.startsWith("kfc/udp/merged/") && name.endsWith(".class");
    }

    static String relocate(String internal, String g) {
        if (internal.startsWith("kfc/udp/client/mixin/")) return "kfc/udp/mixins/" + g + "/" + internal.substring("kfc/udp/client/mixin/".length());
        // 코어(kfc/udp/core)는 마크·로더와 무관한 같은 바이트라 묶음마다 옮기지 않고 한 벌만 둔다(jar 가 부푸는 것을 막는다)
        if (internal.startsWith("kfc/udp/") && !internal.startsWith("kfc/udp/merged/") && !internal.startsWith("kfc/udp/core/")) return "kfc/udp/" + g + "/" + internal.substring("kfc/udp/".length());
        return internal;
    }

    static String groupKey(Variant v) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        for (var e : new TreeMap<>(v.entries()).entrySet()) {
            if (!ours(e.getKey())) continue;
            md.update(e.getKey().getBytes(StandardCharsets.UTF_8));
            md.update(e.getValue());
        }
        md.update(String.join(",", list(v.mixinJson(), "client")).getBytes(StandardCharsets.UTF_8));
        md.update(String.join(",", list(v.commonJson(), "mixins")).getBytes(StandardCharsets.UTF_8));
        md.update(String.join(",", list(v.commonJson(), "server")).getBytes(StandardCharsets.UTF_8));
        if (v.refmapName() != null) md.update(v.entries().get(v.refmapName()));
        if (v.commonRefmap() != null) md.update(v.entries().get(v.commonRefmap()));
        return HexFormat.of().formatHex(md.digest());
    }

    /** 첫 jar 의 fabric.mod.json 에서 진입점·믹스인·마크 버전·로더 버전만 바꾼다. */
    static String fabricModJson(List<Variant> variants, List<String> configs, List<String> commonConfigs) {
        String json = new String(variants.get(0).entries().get("fabric.mod.json"), StandardCharsets.UTF_8);
        String loader = variants.stream()
                .map(v -> field(new String(v.entries().get("fabric.mod.json"), StandardCharsets.UTF_8), "fabricloader"))
                .max((a, b) -> compare(versionKey(a), versionKey(b))).orElseThrow();
        StringBuilder mixins = new StringBuilder("\"mixins\": [");
        for (int i = 0; i < configs.size(); i++) {
            mixins.append(i == 0 ? "" : ",").append("\n\t\t{ \"config\": \"").append(configs.get(i)).append("\", \"environment\": \"client\" }");
        }
        for (String c : commonConfigs) mixins.append(",\n\t\t\"").append(c).append("\""); // 환경 제한 없음 — 서버용은 MixinSelectCommon 이 거른다
        mixins.append("\n\t]");
        List<String> versions = new ArrayList<>(variants.stream().map(Variant::mc).toList());
        ALIASES.keySet().stream().sorted().filter(a -> versions.contains(ALIASES.get(a))).forEach(versions::add);
        String mcs = String.join(", ", versions.stream().map(v -> "\"" + v + "\"").toList());
        return json
                .replace("\"kfc.udp.client.KfcudpClient\"", "\"kfc.udp.merged.Entry\"")
                .replace("\"kfc.udp.server.KfcudpServer\"", "\"kfc.udp.merged.ServerEntry\"")
                .replaceFirst("(?s)\"mixins\"\\s*:\\s*\\[.*?\\]", Matcher.quoteReplacement(mixins.toString()))
                .replaceFirst("\"minecraft\"\\s*:\\s*\"[^\"]*\"", Matcher.quoteReplacement("\"minecraft\": [" + mcs + "]"))
                .replaceFirst("\"fabricloader\"\\s*:\\s*\"[^\"]*\"", Matcher.quoteReplacement("\"fabricloader\": \"" + loader + "\""));
    }


    /** NeoForge 노드 jar 에서 옮길 클래스: 우리 코드(kfc/udp, 한 벌짜리 merged·nfmerged 는 빼고)와 Fabric API 호환 클래스(net/fabricmc). */
    static boolean neoOurs(String name) {
        if (!name.endsWith(".class")) return false;
        if (name.startsWith("net/fabricmc/")) return true;
        return name.startsWith("kfc/udp/") && !name.startsWith("kfc/udp/merged/") && !name.startsWith("kfc/udp/nfmerged/");
    }

    static String relocateNeo(String internal, String g) {
        if (internal.startsWith("net/fabricmc/")) return "kfc/udp/" + g + "/compat/" + internal.substring("net/fabricmc/".length());
        if (internal.startsWith("kfc/udp/") && !internal.startsWith("kfc/udp/merged/") && !internal.startsWith("kfc/udp/nfmerged/") && !internal.startsWith("kfc/udp/core/"))
            return "kfc/udp/" + g + "/" + internal.substring("kfc/udp/".length());
        return internal;
    }

    static String neoGroupKey(Variant v) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        // 클래스는 jar 에 실제로 들어갈 모양(묶음 이름을 자리표시자로 옮긴 것)으로 해시한다 — 원본 바이트는 노드마다 상수 풀 순서 같은 컴파일 흔적이 달라서
        // 내용이 같은 노드(예: 1.21 과 1.21.1)도 다른 묶음이 됐다. ASM 으로 한 번 다시 쓰면 그 흔적이 사라진다.
        Remapper same = new Remapper() {
            @Override public String map(String name) { return relocateNeo(name, "n@"); }
        };
        for (var e : new TreeMap<>(v.entries()).entrySet()) {
            String k = e.getKey();
            if (!neoOurs(k) && !(k.startsWith("instant-p2p.") && k.endsWith(".mixins.json")) && !k.endsWith("refmap.json")) continue;
            if (k.endsWith(".class") && neoOurs(k)) {
                md.update(k.getBytes(StandardCharsets.UTF_8));
                ClassWriter cw = new ClassWriter(0);
                new ClassReader(e.getValue()).accept(new ClassRemapper(cw, same), 0);
                md.update(cw.toByteArray());
            } else {
                // 믹스인 설정·refmap 은 이름과 내용에 마크 버전이 들어 있다(client-instant-p2p-1.21-refmap.json) — 버전만 가리고 비교해야 내용이 같은 노드가 한 묶음이 된다
                md.update(k.replace(v.mc(), "@MC").getBytes(StandardCharsets.UTF_8));
                md.update(new String(e.getValue(), StandardCharsets.UTF_8).replace(v.mc(), "@MC").getBytes(StandardCharsets.UTF_8));
            }
        }
        return HexFormat.of().formatHex(md.digest());
    }

    /** NeoForge 설명 파일: 믹스인 설정은 묶음별 것으로 바꾸고, 마크·NeoForge 버전 범위는 지원하는 모든 버전을 덮게 넓힌다. */
    static String neoModsToml(String toml, List<String> configs, List<String> mcs) {
        toml = toml.replaceAll("\\[\\[mixins\\]\\]\\s*config\\s*=\\s*\"[^\"]*\"\\s*", "");
        StringBuilder mx = new StringBuilder();
        for (String c : configs) mx.append("[[mixins]]\nconfig = \"").append(c).append("\"\n\n");
        int at = toml.indexOf("[[dependencies");
        toml = toml.substring(0, at) + mx + toml.substring(at);
        List<Integer> lo = null, hi = null;
        for (String mc : mcs) {
            List<Integer> k = versionKey(mc);
            if (lo == null || compare(k, lo) < 0) lo = k;
            if (hi == null || compare(k, hi) > 0) hi = k;
        }
        String low = String.join(".", lo.stream().map(String::valueOf).toList());
        String up = hi.get(0) + "." + (hi.get(1) + 1); // 지원하는 가장 높은 minor 의 다음 minor 앞까지
        toml = toml.replaceFirst("(modId = \"neoforge\"\\s*type = \"required\"\\s*versionRange = )\"[^\"]*\"", "$1" + Matcher.quoteReplacement("\"[" + low + ",)\""));
        toml = toml.replaceFirst("(modId = \"minecraft\"\\s*type = \"required\"\\s*versionRange = )\"[^\"]*\"", "$1" + Matcher.quoteReplacement("\"[" + low + "," + up + ")\""));
        return toml;
    }

    static List<Integer> versionKey(String s) {
        List<Integer> k = new ArrayList<>();
        for (String p : s.replaceAll("[^0-9.]", "").split("\\.")) if (!p.isEmpty()) k.add(Integer.parseInt(p));
        return k;
    }

    static int compare(List<Integer> a, List<Integer> b) {
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int x = i < a.size() ? a.get(i) : 0, y = i < b.size() ? b.get(i) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    static String field(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    static List<String> list(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(json);
        List<String> out = new ArrayList<>();
        if (!m.find()) return out;
        Matcher s = Pattern.compile("\"([^\"]+)\"").matcher(m.group(1));
        while (s.find()) out.add(s.group(1));
        return out;
    }

    static Map<String, byte[]> read(Path jar) throws IOException {
        Map<String, byte[]> m = new LinkedHashMap<>();
        try (JarInputStream in = new JarInputStream(Files.newInputStream(jar))) {
            Manifest mf = in.getManifest();
            if (mf != null) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                mf.write(b);
                m.put("META-INF/MANIFEST.MF", b.toByteArray());
            }
            for (JarEntry e; (e = in.getNextJarEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                // 개발 자동 시험(DevAuto)은 개발 환경에서만 일한다 — 묶음마다 복제되는 클래스라 배포 jar 에서는 뺀다(부르는 쪽이 클래스가 없어도 넘어간다)
                if (System.getenv("KFCUDP_KEEP_DEVAUTO") != null || !e.getName().startsWith("kfc/udp/client/DevAuto")) m.put(e.getName(), data); // 시험용 jar(-PdevJar)만 남긴다
            }
        }
        return m;
    }
}
