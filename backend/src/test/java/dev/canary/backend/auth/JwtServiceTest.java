package dev.canary.backend.auth;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link JwtService} — issue, verify, tamper, expiry.
 *
 * @author Saamarth Attray
 */
class JwtServiceTest {

    private final JwtService jwt =
        new JwtService("test-secret-that-is-definitely-long-enough-32+", 3600);

    @Test
    void issuedToken_verifiesAndCarriesClaims() {
        String token = jwt.issue("u_123", "t_abc", "ADMIN");
        Optional<AuthPrincipal> principal = jwt.verify(token);

        assertThat(principal).isPresent();
        assertThat(principal.get().userId()).isEqualTo("u_123");
        assertThat(principal.get().tenantId()).isEqualTo("t_abc");
        assertThat(principal.get().role()).isEqualTo("ADMIN");
    }

    @Test
    void tamperedToken_failsVerification() {
        String token = jwt.issue("u_123", "t_abc", "ADMIN");
        // Flip a character in the signature segment.
        String tampered = token.substring(0, token.length() - 2)
            + (token.charAt(token.length() - 1) == 'A' ? "B" : "A");
        assertThat(jwt.verify(tampered)).isEmpty();
    }

    @Test
    void garbageToken_failsVerification() {
        assertThat(jwt.verify("not.a.jwt")).isEmpty();
        assertThat(jwt.verify("")).isEmpty();
    }

    @Test
    void tokenSignedWithDifferentKey_failsVerification() {
        JwtService other = new JwtService("a-completely-different-signing-secret-key", 3600);
        String foreign = other.issue("u_x", "t_evil", "ADMIN");
        // Our instance must reject a token it didn't sign — this is the cross-tenant
        // forgery guard: you can't mint your own token for someone else's tenant.
        assertThat(jwt.verify(foreign)).isEmpty();
    }

    @Test
    void expiredToken_failsVerification() throws InterruptedException {
        JwtService shortLived = new JwtService("test-secret-that-is-definitely-long-enough-32+", 0);
        String token = shortLived.issue("u_1", "t_1", "ADMIN");
        Thread.sleep(1100); // let it expire (ttl=0 → already expired)
        assertThat(shortLived.verify(token)).isEmpty();
    }
}
