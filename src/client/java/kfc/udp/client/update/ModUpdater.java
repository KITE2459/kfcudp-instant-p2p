package kfc.udp.client.update;

import kfc.udp.client.signaling.BuildProof;
import kfc.udp.client.signaling.ModVersionCheck;
import kfc.udp.client.util.P2PConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

/**
 * [업데이트] 버튼 — 서명이 확인된 매니페스트(UpdateManifest)의 jar 를 받아 sha256·크기를 대조하고, 게임이 끝날 때 옛 jar 와 바꾼다.
 * <p>
 * 순서: 내 jar 옆에 {@code instant-p2p-<버전>.jar.part} 로 받는다 → 크기·sha256 이 맞으면 {@code .jar.pending} 으로 이름을 바꾼다 →
 * 게임이 끝날 때(종료 훅) 옛 jar 를 지우고 pending 을 {@code instant-p2p-<버전>.jar} 로 바꾼다. 둘 다 .jar 로 끝나는 순간이 없어야 한다 —
 * Fabric 은 mods 폴더의 .jar 를 전부 읽어서, 옛 jar 와 새 jar 가 같이 있으면 "duplicate mod" 로 게임이 켜지지 않는다.
 * <p>
 * 윈도우는 실행 중인 jar 가 잠겨 있어 종료 훅 안에서도 지울 수 없다. 그래서 훅이 숨긴 PowerShell 을 하나 띄워, 이 게임 프로세스가
 * 끝나기를 기다렸다 바꾸게 한다(경로는 명령 글자가 아니라 환경변수로 넘긴다 — 사용자 이름에 따옴표가 있어도 명령이 깨지지 않게).
 * 그 밖의 OS 는 열린 파일도 지울 수 있어 훅에서 바로 바꾼다. 강제 종료처럼 훅이 못 돈 경우는 다음 실행 때 {@link #resumePending}
 * 이 pending 을 찾아 다시 예약한다 — 그래서 실패해도 옛 버전으로 켜질 뿐 게임이 깨지지 않는다.
 * <p>
 * Modrinth 앱·CurseForge 처럼 런처가 mods 폴더를 관리하면 런처가 파일을 되돌릴 수 있다 — 그건 런처의 일이라 여기서 막지 않는다.
 */
public final class ModUpdater {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-update");
    private static final String PREFIX = "instant-p2p-", PART = ".part", PENDING = ".pending";

    public enum Phase { IDLE, DOWNLOADING, READY, FAILED }

    private static volatile Phase phase = Phase.IDLE;
    private static volatile long received, total;
    /** READY 일 때 다시 시작하면 바뀔 버전, FAILED 일 때 사용자에게 보일 이유(번역된 문장). */
    private static volatile String readyVersion = "", error = "";
    /** 종료 훅이 바꿀 파일 — 훅은 한 번만 등록하고, 값은 마지막 예약을 따른다. */
    private static volatile Path swapOld, swapPending, swapTarget;
    private static boolean hookAdded;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL) // https → http 로 내려가는 리다이렉트는 따라가지 않는다
            .build();

    private ModUpdater() {}

    public static Phase phase() {
        return phase;
    }

    /** 받은 비율(0~100). 크기를 모르면 0. */
    public static int percent() {
        long t = total;
        return t <= 0 ? 0 : (int) Math.min(100, received * 100 / t);
    }

    public static String readyVersion() {
        return readyVersion;
    }

    public static String error() {
        return error;
    }

    /** 받기 시작 — 이미 받는 중이거나 받아 둔 게 있으면 아무 일도 안 한다. 네트워크라 별도 스레드에서 돈다. */
    public static synchronized void start(UpdateManifest m) {
        if (phase == Phase.DOWNLOADING || phase == Phase.READY) return;
        phase = Phase.DOWNLOADING;
        received = 0;
        total = m.size();
        error = "";
        Thread t = new Thread(() -> run(m), "instant-p2p-update");
        t.setDaemon(true);
        t.start();
    }

    private static void run(UpdateManifest m) {
        Path jar = BuildProof.ownJar();
        if (jar == null) {
            fail("update.err.dev", null);
            return;
        }
        Path dir = jar.getParent();
        String name = PREFIX + m.version() + ".jar";
        Path part = dir.resolve(name + PART), pending = dir.resolve(name + PENDING), target = dir.resolve(name);
        try {
            download(m, part);
        } catch (VerifyException e) {
            deleteQuietly(part);
            fail("update.err.verify", e);
            return;
        } catch (Exception e) {
            deleteQuietly(part);
            fail("update.err.download", e);
            return;
        }
        try {
            Files.move(part, pending, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            deleteQuietly(part);
            fail("update.err.write", e);
            return;
        }
        schedule(jar, pending, target);
        readyVersion = m.version();
        phase = Phase.READY;
        LOG.info("[update] {} 를 받아 두었다 — 게임을 끝내면 {} 대신 들어간다", name, jar.getFileName());
    }

    private static final class VerifyException extends IOException {
        VerifyException(String message) {
            super(message);
        }
    }

    private static void download(UpdateManifest m, Path part) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(m.url()).timeout(Duration.ofSeconds(20)).GET().build();
        HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = res.body()) {
            if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
            if (!m.url().getScheme().equals(res.uri().getScheme())) throw new IOException("scheme changed by redirect");
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long n = 0;
            try (OutputStream out = Files.newOutputStream(part)) {
                byte[] buf = new byte[1 << 16];
                int r;
                while ((r = in.read(buf)) > 0) {
                    n += r;
                    if (n > m.size()) throw new VerifyException("larger than the manifest says");
                    md.update(buf, 0, r);
                    out.write(buf, 0, r);
                    received = n;
                }
            }
            if (n != m.size()) throw new VerifyException("size " + n + " != " + m.size());
            String sha = HexFormat.of().formatHex(md.digest());
            if (!sha.equals(m.sha256())) throw new VerifyException("sha256 mismatch");
        }
    }

    private static void fail(String key, Exception e) {
        error = kfc.udp.client.util.L10n.t(key);
        phase = Phase.FAILED;
        if (e != null) LOG.warn("[update] 실패({}): {}", key, e.toString());
        else LOG.warn("[update] 실패({})", key);
    }

    /**
     * 시작할 때 한 번 — 지난번에 받아 두고 못 바꾼 pending 이 있으면(강제 종료 등) 다시 예약하고, 이미 지난 버전의 찌꺼기는 지운다.
     * 이렇게 해 두면 방 목록 배너도 "다시 시작하면 적용"을 띄운다.
     */
    public static void resumePending() {
        Path jar = BuildProof.ownJar();
        if (jar == null) return;
        Path dir = jar.getParent();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, PREFIX + "*.jar" + PENDING)) {
            for (Path p : ds) {
                String file = p.getFileName().toString();
                String version = file.substring(PREFIX.length(), file.length() - ".jar".length() - PENDING.length());
                if (ModVersionCheck.compare(version, P2PConfig.MOD_VERSION) > 0 && phase != Phase.READY) {
                    schedule(jar, p, dir.resolve(file.substring(0, file.length() - PENDING.length())));
                    readyVersion = version;
                    phase = Phase.READY;
                    LOG.info("[update] 지난번에 받아 둔 {} 를 이번 종료 때 다시 바꾼다", file);
                } else {
                    deleteQuietly(p);
                }
            }
            try (DirectoryStream<Path> parts = Files.newDirectoryStream(dir, PREFIX + "*.jar" + PART)) {
                for (Path p : parts) deleteQuietly(p); // 받다 만 파일
            }
        } catch (IOException e) {
            LOG.debug("[update] mods 폴더를 보지 못했다: {}", e.toString());
        }
    }

    private static synchronized void schedule(Path old, Path pending, Path target) {
        swapOld = old;
        swapPending = pending;
        swapTarget = target;
        if (hookAdded) return;
        hookAdded = true;
        Runtime.getRuntime().addShutdownHook(new Thread(ModUpdater::swapOnExit, "instant-p2p-update-swap"));
    }

    private static void swapOnExit() {
        Path old = swapOld, pending = swapPending, target = swapTarget;
        try {
            if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                        "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-Command", WINDOWS_SWAP);
                pb.environment().put("IP2P_PID", Long.toString(ProcessHandle.current().pid()));
                pb.environment().put("IP2P_OLD", old.toString());
                pb.environment().put("IP2P_PENDING", pending.toString());
                pb.environment().put("IP2P_NEW", target.toString());
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
                pb.start();
            } else {
                Files.deleteIfExists(old);
                Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            // 종료 중이라 로그가 남지 않을 수도 있다 — 다음 실행의 resumePending 이 다시 시도한다
            LOG.warn("[update] 종료 때 jar 를 바꾸지 못했다: {}", e.toString());
        }
    }

    /**
     * 게임 프로세스가 끝나기를 기다렸다가(잠금이 풀릴 때까지 최대 60초 더 재시도) 옛 jar 를 지우고, 지워졌을 때만 새 jar 를 제자리에 둔다 —
     * 옛 jar 가 남은 채 새 jar 를 두면 다음 실행이 "duplicate mod" 로 깨진다. 실패하면 pending 이 남아 다음 실행이 다시 예약한다.
     */
    private static final String WINDOWS_SWAP = String.join("\n",
            "$ErrorActionPreference = 'SilentlyContinue'",
            "Wait-Process -Id ([int]$env:IP2P_PID)",
            "for ($i = 0; $i -lt 120; $i++) {",
            "  Remove-Item -LiteralPath $env:IP2P_OLD -Force",
            "  if (-not (Test-Path -LiteralPath $env:IP2P_OLD)) { break }",
            "  Start-Sleep -Milliseconds 500",
            "}",
            "if (-not (Test-Path -LiteralPath $env:IP2P_OLD)) {",
            "  Move-Item -LiteralPath $env:IP2P_PENDING -Destination $env:IP2P_NEW -Force",
            "}");

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            LOG.debug("[update] {} 를 지우지 못했다: {}", p.getFileName(), e.toString());
        }
    }
}
