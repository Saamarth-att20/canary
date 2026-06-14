package dev.canary.backend.security;

import dev.canary.backend.security.crypto.SecretCipher;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link SecretCipher} — round-trip, uniqueness, legacy tolerance.
 *
 * @author Saamarth Attray
 */
class SecretCipherTest {

    private final SecretCipher cipher = new SecretCipher("a-strong-test-master-key-32-chars!!");

    @Test
    void encryptThenDecrypt_recoversPlaintext() {
        String secret = "whsec_abc123_some_webhook_secret";
        String enc = cipher.encrypt(secret);
        assertThat(enc).startsWith("v1:").isNotEqualTo(secret);
        assertThat(cipher.decrypt(enc)).isEqualTo(secret);
    }

    @Test
    void encryptionIsNonDeterministic() {
        // Same plaintext encrypts to different ciphertext each time (random IV).
        String a = cipher.encrypt("same-value");
        String b = cipher.encrypt("same-value");
        assertThat(a).isNotEqualTo(b);
        assertThat(cipher.decrypt(a)).isEqualTo(cipher.decrypt(b)).isEqualTo("same-value");
    }

    @Test
    void decrypt_toleratesLegacyPlaintext() {
        // A value without the v1: prefix is treated as legacy plaintext.
        assertThat(cipher.decrypt("legacy-plain-secret")).isEqualTo("legacy-plain-secret");
    }

    @Test
    void wrongKey_cannotDecrypt() {
        String enc = cipher.encrypt("secret");
        SecretCipher other = new SecretCipher("a-completely-different-master-key-xyz");
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> other.decrypt(enc));
    }
}
