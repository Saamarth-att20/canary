package dev.canary.backend.security.crypto;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Authenticated symmetric encryption for secrets at rest (AES-256-GCM).
 *
 * Used to encrypt per-tenant webhook secrets before they touch the database, so a
 * database dump alone never exposes usable signing secrets — an attacker would
 * also need the master key, which lives in the environment, not the DB.
 *
 * Wire format (base64):  [12-byte IV][ciphertext][16-byte GCM tag]
 * A version prefix ("v1:") allows future key rotation / algorithm changes.
 *
 * The master key comes from {@code canary.crypto.master-key}. In dev a default is
 * derived so the app runs out of the box; production MUST set a real 32-byte key
 * (the app logs a loud warning if it's running on the dev default).
 *
 * @author Saamarth Attray
 */
@Component
public class SecretCipher {

    private static final Logger log = LoggerFactory.getLogger(SecretCipher.class);
    private static final String PREFIX = "v1:";
    private static final String TRANSFORM = "AES/GCM/NoPadding";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final String DEV_DEFAULT = "canary-dev-master-key-change-me!!";

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(@Value("${canary.crypto.master-key:}") String configuredKey) {
        String material = (configuredKey == null || configuredKey.isBlank())
            ? DEV_DEFAULT : configuredKey;
        if (DEV_DEFAULT.equals(material)) {
            log.warn("SecretCipher is using the DEV DEFAULT master key. " +
                     "Set canary.crypto.master-key (32+ chars) before production — " +
                     "secrets encrypted with the default are NOT secure.");
        }
        // Derive a stable 256-bit key from the configured material via SHA-256, so
        // any sufficiently long passphrase works without manual key formatting.
        this.key = new SecretKeySpec(sha256(material), "AES");
    }

    /** Encrypt a plaintext string. Returns a versioned base64 token. */
    public String encrypt(String plaintext) {
        if (plaintext == null) return null;
        try {
            byte[] iv = new byte[IV_LEN];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    /**
     * Decrypt a token produced by {@link #encrypt}. For resilience during the
     * transition from plaintext storage, a value without the version prefix is
     * returned as-is (assumed legacy plaintext) so existing rows keep working.
     */
    public String decrypt(String token) {
        if (token == null) return null;
        if (!token.startsWith(PREFIX)) {
            return token; // legacy plaintext — tolerate, will be re-encrypted on next write
        }
        try {
            byte[] raw = Base64.getDecoder().decode(token.substring(PREFIX.length()));
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(raw, 0, iv, 0, IV_LEN);
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] pt = cipher.doFinal(raw, IV_LEN, raw.length - IV_LEN);
            return new String(pt, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Decryption failed", e);
        }
    }

    private static byte[] sha256(String s) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
