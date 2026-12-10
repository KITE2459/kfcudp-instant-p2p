import net.fabricmc.mappingio.MappingReader;
import net.fabricmc.mappingio.adapter.MappingSourceNsSwitch;
import net.fabricmc.mappingio.format.MappingFormat;
import net.fabricmc.mappingio.tree.MappingTree;
import net.fabricmc.mappingio.tree.MemoryMappingTree;
import net.fabricmc.tinyremapper.IMappingProvider;
import net.fabricmc.tinyremapper.NonClassCopyMode;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fabric 1.21.x 노드의 배포 jar(intermediary 이름)를 NeoForge 1.21.x 가 쓰는 Mojang 이름으로 옮긴다.
 * <pre>
 *   java -cp tiny-remapper:mapping-io:asm… NeoRemap.java --in fabric.jar --out mojmap.jar --tiny intermediary-v2.tiny --moj client.txt [--moj server.txt] --cp mc-intermediary.jar …
 * </pre>
 * 하는 일: (1) 클래스·필드·메서드 이름을 intermediary → Mojang 으로(TinyRemapper, 상속 관계는 --cp 의 마크 jar 로 푼다),
 * (2) 믹스인 refmap 의 값(대상 메서드·필드 이름)을 같은 이름으로 바꾼다 — 믹스인 클래스의 @Inject 문자열은 yarn 이름 그대로 두고, 런타임에 refmap 이 Mojang 이름으로 풀어 준다.
 * 그 밖의 파일은 그대로 복사한다. 처리가 끝나면 바꾸지 못한 refmap 항목을 알린다.
 */
public class NeoRemap {
    public static void main(String[] args) throws Exception {
        Path in = null, out = null, tiny = null, overlay = null;
        List<Path> moj = new ArrayList<>(), cp = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--in" -> in = Path.of(args[++i]);
                case "--out" -> out = Path.of(args[++i]);
                case "--tiny" -> tiny = Path.of(args[++i]);
                case "--moj" -> moj.add(Path.of(args[++i]));
                case "--cp" -> cp.add(Path.of(args[++i]));
                case "--overlay" -> overlay = Path.of(args[++i]);
                default -> throw new IllegalArgumentException("모르는 인자: " + args[i]);
            }
        }
        MemoryMappingTree inter = new MemoryMappingTree();
        MappingReader.read(tiny, MappingFormat.TINY_2_FILE, inter);
        MemoryMappingTree mj = new MemoryMappingTree();
        for (Path p : moj) MappingReader.read(p, MappingFormat.PROGUARD_FILE, new MappingSourceNsSwitch(mj, "target")); // 원본 이름(official)을 앞으로
        int im = inter.getNamespaceId("intermediary");

        Map<String, String> classes = new HashMap<>(), fields = new HashMap<>(), methods = new HashMap<>();
        IMappingProvider provider = acceptor -> {
            for (MappingTree.ClassMapping c : inter.getClasses()) {
                String imName = c.getDstName(im), off = c.getSrcName();
                MappingTree.ClassMapping mc = mj.getClass(off);
                String mjName = mc != null && mc.getDstName(0) != null ? mc.getDstName(0) : imName;
                if (!mjName.equals(imName)) { acceptor.acceptClass(imName, mjName); }
                classes.put(imName, mjName);
                if (mc == null) continue;
                for (MappingTree.MethodMapping m : c.getMethods()) {
                    MappingTree.MethodMapping mm = mc.getMethod(m.getSrcName(), m.getSrcDesc());
                    if (mm == null || mm.getDstName(0) == null) continue;
                    String imN = m.getDstName(im), imD = m.getDstDesc(im);
                    acceptor.acceptMethod(new IMappingProvider.Member(imName, imN, imD), mm.getDstName(0));
                    methods.put(imName + "." + imN + imD, mm.getDstName(0));
                }
                for (MappingTree.FieldMapping f : c.getFields()) {
                    MappingTree.FieldMapping fm = mc.getField(f.getSrcName(), f.getSrcDesc());
                    if (fm == null || fm.getDstName(0) == null) continue;
                    String imN = f.getDstName(im), imD = f.getDstDesc(im);
                    acceptor.acceptField(new IMappingProvider.Member(imName, imN, imD), fm.getDstName(0));
                    fields.put(imN, fm.getDstName(0)); // intermediary 필드 이름은 전체에서 유일하다(field_12345)
                }
            }
        };
        Files.deleteIfExists(out);
        TinyRemapper remapper = TinyRemapper.newRemapper().withMappings(provider).ignoreConflicts(true)
                // @Shadow 필드·메서드의 이름은 믹스인 클래스 쪽에 있어서 대상 클래스의 이름을 따라 바꿔야 한다(HARD). @Inject·@Accessor 의 문자열은 refmap 이 푼다 — SOFT 는 켜지 않는다
                .extension(new net.fabricmc.tinyremapper.extension.mixin.MixinExtension(EnumSet.of(net.fabricmc.tinyremapper.extension.mixin.MixinExtension.AnnotationTarget.HARD)))
                .build();
        try (OutputConsumerPath consumer = new OutputConsumerPath.Builder(out).assumeArchive(true).build()) {
            remapper.readInputs(in);
            remapper.readClassPath(cp.toArray(Path[]::new));
            remapper.apply(consumer);
            consumer.addNonClassFiles(in, NonClassCopyMode.UNCHANGED, remapper);
        } finally {
            remapper.finish();
        }

        // 상속 관계 — intermediary 는 맨 처음 선언한 클래스에만 이름이 있어서, refmap 의 소유 클래스가 물려받은 메서드는 위로 올라가며 찾는다
        Map<String, List<String>> supers = new HashMap<>();
        for (Path jar : cp) {
            try (var zf = new java.util.zip.ZipFile(jar.toFile())) {
                for (var en = zf.entries(); en.hasMoreElements(); ) {
                    var ze = en.nextElement();
                    if (!ze.getName().endsWith(".class")) continue;
                    try (var is = zf.getInputStream(ze)) {
                        var cr = new org.objectweb.asm.ClassReader(is);
                        List<String> l = new ArrayList<>();
                        if (cr.getSuperName() != null) l.add(cr.getSuperName());
                        l.addAll(Arrays.asList(cr.getInterfaces()));
                        supers.put(cr.getClassName(), l);
                    }
                }
            }
        }

        // refmap 값을 같은 이름으로 — 파일을 다시 쓰려고 임시 zip 파일 시스템으로 연다
        int fixed = 0, miss = 0;
        try (var fs = java.nio.file.FileSystems.newFileSystem(out)) {
            for (Path root : fs.getRootDirectories()) {
                try (var s = Files.list(root)) {
                    for (Path f : s.filter(x -> x.getFileName().toString().endsWith("refmap.json")).toList()) {
                        String json = Files.readString(f, StandardCharsets.UTF_8);
                        Matcher m = Pattern.compile("(\"[^\"]+\"\\s*:\\s*)\"([^\"]+)\"").matcher(json);
                        StringBuilder sb = new StringBuilder();
                        while (m.find()) {
                            String v = m.group(2), r = mapRef(v, classes, methods, fields, supers);
                            if (r == null) { miss++; System.out.println("  바꾸지 못한 refmap 항목: " + v); r = v; } else fixed++;
                            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + "\"" + r + "\""));
                        }
                        m.appendTail(sb);
                        Files.writeString(f, sb.toString(), StandardCharsets.UTF_8);
                    }
                }
            }
        }
        // Fabric 쪽 진입점·설명 파일은 뺀다. NeoForge 쪽 jar(--overlay: src/neoforge 의 호환 계층·진입점·설명 파일)를 얹는다 — 이미 있는 이름은 건드리지 않는다.
        if (overlay != null) {
            try (var fs = java.nio.file.FileSystems.newFileSystem(out); var ov = java.nio.file.FileSystems.newFileSystem(overlay)) {
                try (var s = Files.walk(fs.getPath("/kfc/udp/merged"))) { for (Path f : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f); } catch (java.nio.file.NoSuchFileException ignore) {}
                Files.deleteIfExists(fs.getPath("/fabric.mod.json"));
                Files.deleteIfExists(fs.getPath("/module-info.class")); // kwik 의 모듈 선언이 남으면 jar 전체가 모듈로 읽혀 의존 모듈(hkdf)을 찾는다
                Path root = ov.getPath("/");
                try (var s = Files.walk(root)) {
                    for (Path f : s.filter(Files::isRegularFile).toList()) {
                        String rel = root.relativize(f).toString().replace(java.io.File.separatorChar, '/');
                        if (rel.equals("META-INF/MANIFEST.MF") || rel.endsWith("module-info.class")) continue;
                        Path dst = fs.getPath("/" + rel);
                        if (Files.exists(dst)) continue;
                        if (dst.getParent() != null) Files.createDirectories(dst.getParent());
                        Files.copy(f, dst);
                    }
                }
            }
        }
        System.out.println("  NeoRemap: " + in.getFileName() + " → " + out.getFileName() + " (refmap 항목 " + fixed + "개 변환, 실패 " + miss + "개)");
    }

    static final Pattern METHOD = Pattern.compile("^(L[^;]+;)?([A-Za-z_0-9$<>]+)(\\(.*)$");
    static final Pattern FIELD = Pattern.compile("^(L[^;]+;)?([A-Za-z_0-9$]+):(.+)$");

    /** refmap 값 하나(메서드 참조·필드 참조·클래스 참조)를 Mojang 이름으로. 못 바꾸면 null. */
    static String mapRef(String v, Map<String, String> classes, Map<String, String> methods, Map<String, String> fields, Map<String, List<String>> supers) {
        Matcher fm = FIELD.matcher(v);
        if (fm.matches() && !v.contains("(")) {
            String name = fields.get(fm.group(2));
            if (name == null) return v.startsWith("field_") ? null : v; // 이름이 intermediary 가 아니면 건드리지 않는다
            return (fm.group(1) == null ? "" : mapDesc(fm.group(1), classes)) + name + ":" + mapDesc(fm.group(3), classes);
        }
        Matcher mm = METHOD.matcher(v);
        if (mm.matches()) {
            String owner = mm.group(1) == null ? null : mm.group(1).substring(1, mm.group(1).length() - 1);
            String name = mm.group(2), desc = mm.group(3);
            String mapped = owner == null ? null : findMethod(owner, name, desc, methods, supers, new HashSet<>());
            if (mapped == null) {
                if (!name.startsWith("method_")) return v; // 이름이 intermediary 가 아니다(생성자·직접 쓴 이름) — 타입만 바꾼다
                return null;
            }
            return "L" + classes.getOrDefault(owner, owner) + ";" + mapped + mapDesc(desc, classes);
        }
        if (v.startsWith("L") && v.endsWith(";")) return mapDesc(v, classes);
        return v;
    }

    static String findMethod(String owner, String name, String desc, Map<String, String> methods, Map<String, List<String>> supers, Set<String> seen) {
        if (!seen.add(owner)) return null;
        String m = methods.get(owner + "." + name + desc);
        if (m != null) return m;
        for (String s : supers.getOrDefault(owner, List.of())) {
            m = findMethod(s, name, desc, methods, supers, seen);
            if (m != null) return m;
        }
        return null;
    }

    static final Pattern CLS = Pattern.compile("L([^;\\[(]+);");

    static String mapDesc(String desc, Map<String, String> classes) {
        Matcher m = CLS.matcher(desc);
        StringBuilder sb = new StringBuilder();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement("L" + classes.getOrDefault(m.group(1), m.group(1)) + ";"));
        m.appendTail(sb);
        return sb.toString();
    }
}
