package kfc.udp.core.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;

/**
 * 비밀 키 파일 — 설정 폴더 <b>밖</b> {@code ~/.instant-p2p/keys/} 에 두어 설정 폴더를 백업·공유해도 키가 따라가지 않게 한다. 홈에 못 쓰면(일부 컨테이너)
 * 설정 폴더 안의 대체 파일에 두고 경고한다. {@link TokenStore}(로그인 정보 암호화)와 IP 밴 목록(HMAC)이 같은 방식으로 쓴다.
 */
public final class KeyFile {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-auth");
    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path homeFile;
    private final Path localFile;

    KeyFile(Path homeFile, Path localFile) {
        this.homeFile = homeFile;
        this.localFile = localFile;
    }

    /** {@code ~/.instant-p2p/keys/<serverId><suffix>.key}, 대체는 {@code <configDir>/<localName>}. */
    public static KeyFile of(Path configDir, String serverId, String suffix, String localName) {
        String home = System.getProperty("user.home");
        Path homeFile = home == null || home.isBlank() ? null : Path.of(home, ".instant-p2p", "keys", serverId + suffix + ".key");
        return new KeyFile(homeFile, configDir.resolve(localName));
    }

    /** 있으면 읽고 없으면 새로 만든다. */
    public byte[] readOrCreate() throws IOException {
        byte[] k = read();
        return k != null ? k : create();
    }

    byte[] read() throws IOException {
        for (Path p : new Path[]{homeFile, localFile}) {
            if (p != null && Files.exists(p)) {
                byte[] k = Files.readAllBytes(p);
                if (k.length == KEY_BYTES) return k;
            }
        }
        return null;
    }

    private byte[] create() throws IOException {
        byte[] key = new byte[KEY_BYTES];
        RANDOM.nextBytes(key);
        if (homeFile != null) {
            try {
                Path dir = homeFile.getParent();
                Files.createDirectories(dir);
                restrict(dir, "rwx------");
                writeAtomically(homeFile, key);
                return key;
            } catch (IOException e) {
                LOG.warn("[auth] 홈 폴더에 키를 둘 수 없다({}) — 설정 폴더의 {} 에 둔다. 설정 폴더를 공유할 때 이 파일은 빼라",
                        e.getMessage(), localFile.getFileName());
            }
        }
        writeAtomically(localFile, key);
        return key;
    }

    static void writeAtomically(Path target, byte[] data) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, data);
        restrict(tmp, "rw-------");
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** POSIX 파일 시스템이면 소유자만 읽게 한다(윈도우는 사용자 프로필 폴더의 ACL 에 맡긴다). */
    static void restrict(Path p, String perms) {
        try {
            Files.setPosixFilePermissions(p, PosixFilePermissions.fromString(perms));
        } catch (UnsupportedOperationException | IOException ignored) {
        }
    }
}
