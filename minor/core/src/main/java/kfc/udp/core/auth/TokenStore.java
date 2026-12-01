package kfc.udp.core.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Optional;

/**
 * 서버 운영자의 로그인 정보(갱신 토큰 등)를 AES-256-GCM 으로 암호화해 저장한다 — Instant-P2P-Bukkit 의 TokenStore 와 같은 설계(MIT, MaGyul).
 * 암호문은 설정 폴더의 {@code account.dat}, 키는 <b>설정 폴더 밖</b> {@code ~/.instant-p2p/keys/<serverId>.key}({@link KeyFile})에 둔다 — 설정 폴더를
 * 백업·공유·업로드해도 키가 따라가지 않아 토큰을 꺼낼 수 없다(같은 OS 계정으로 서버에 접근하는 사람까지 막지는 못한다). serverId 를 AAD 로 묶어 다른
 * 서버의 파일로 바꿔치기해도 풀리지 않는다. 키가 없어지면 다시 로그인하면 된다.
 */
final class TokenStore {

    private static final Logger LOG = LoggerFactory.getLogger("instant-p2p-auth");
    private static final byte[] MAGIC = "IP2PA1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_BYTES = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path dataFile;
    private final KeyFile keyFile;
    private final byte[] aad;

    TokenStore(Path dataFolder, String serverId) {
        this.dataFile = dataFolder.resolve("account.dat");
        this.keyFile = KeyFile.of(dataFolder, serverId, "", ".account.key");
        this.aad = serverId.getBytes(StandardCharsets.UTF_8);
    }

    /** 저장된 평문(JSON). 없거나 풀 수 없으면 empty — 풀 수 없으면 이유를 경고로 남긴다. */
    Optional<String> load() {
        if (!Files.exists(dataFile)) return Optional.empty();
        try {
            byte[] all = Files.readAllBytes(dataFile);
            if (all.length < MAGIC.length + IV_BYTES + 16 || !Arrays.equals(Arrays.copyOf(all, MAGIC.length), MAGIC)) {
                LOG.warn("[auth] 저장된 로그인 파일 형식이 맞지 않는다 — 다시 로그인하라");
                return Optional.empty();
            }
            byte[] key = keyFile.read();
            if (key == null) {
                LOG.warn("[auth] 로그인 정보를 풀 키가 없다(서버 이전·컨테이너 재생성 등) — 다시 로그인하라");
                return Optional.empty();
            }
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, Arrays.copyOfRange(all, MAGIC.length, MAGIC.length + IV_BYTES)));
            c.updateAAD(aad);
            return Optional.of(new String(c.doFinal(all, MAGIC.length + IV_BYTES, all.length - MAGIC.length - IV_BYTES), StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            LOG.warn("[auth] 저장된 로그인 정보를 풀 수 없다(키가 바뀌었거나 파일이 손상됨) — 다시 로그인하라");
            return Optional.empty();
        } catch (IOException e) {
            LOG.warn("[auth] 저장된 로그인 정보를 읽지 못했다: {}", e.getMessage());
            return Optional.empty();
        }
    }

    void save(String plain) throws IOException {
        try {
            byte[] key = keyFile.readOrCreate();
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(aad);
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[MAGIC.length + IV_BYTES + ct.length];
            System.arraycopy(MAGIC, 0, out, 0, MAGIC.length);
            System.arraycopy(iv, 0, out, MAGIC.length, IV_BYTES);
            System.arraycopy(ct, 0, out, MAGIC.length + IV_BYTES, ct.length);
            KeyFile.writeAtomically(dataFile, out);
        } catch (GeneralSecurityException e) {
            throw new IOException("암호화 실패: " + e.getMessage(), e);
        }
    }

    /** 로그아웃 — 암호문만 지운다. 키는 남긴다(암호문 없이는 쓸모가 없고, 같은 serverId 를 복사해 쓰는 서버끼리 키를 같이 쓴다). */
    void delete() {
        try {
            Files.deleteIfExists(dataFile);
        } catch (IOException e) {
            LOG.warn("[auth] {} 삭제 실패: {}", dataFile.getFileName(), e.getMessage());
        }
    }
}
