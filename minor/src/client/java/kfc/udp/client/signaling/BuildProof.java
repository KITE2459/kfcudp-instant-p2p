package kfc.udp.client.signaling;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 내 모드 jar 의 SHA-256 — 접속할 때 서버로 보내 공식 릴리스 목록과 대조하게 한다(서버 clientpolicy.go).
 * <b>증명이 아니라 신호다</b>: 이 코드는 오픈소스라 고친 모드가 공식 해시를 그대로 베껴 보낼 수 있다. 직접 빌드한 포크나 대충 고친 jar 를 알아보는 용도이고,
 * 서버가 강제하는 기능은 이 값과 상관없이 동작한다. 개발 환경(jar 가 아니라 클래스 폴더)에서는 "dev" 를 보낸다.
 */
public final class BuildProof {

    private static volatile String cached;

    private BuildProof() {}

    public static String sha256() {
        String c = cached;
        if (c != null) return c;
        synchronized (BuildProof.class) {
            if (cached == null) cached = compute();
            return cached;
        }
    }

    /**
     * 게임이 실제로 읽은 내 모드 jar 파일(통합 jar 그 자체 — 안에 중첩된 jar 가 아니다). 개발 환경처럼 jar 가 아니면 null.
     * 자동 업데이트(ModUpdater)도 이 파일을 갈아끼운다.
     */
    public static Path ownJar() {
        var container = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("instant-p2p").orElse(null);
        if (container == null) return null;
        for (Path p : container.getOrigin().getPaths()) {
            if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(".jar")) return p;
        }
        return null;
    }

    private static String compute() {
        try {
            Path p = ownJar();
            if (p == null) return "dev";
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(p)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (Exception ignored) {
            // 읽지 못하면 "dev" — 서버가 공식 빌드로 보지 않을 뿐이다
        }
        return "dev";
    }
}
