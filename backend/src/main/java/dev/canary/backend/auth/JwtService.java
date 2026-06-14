package dev.canary.backend.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Optional;

/**
 * Issues and verifies JSON Web Tokens.
 *
 * The token carries the user id (subject), the tenant id, and the role. The
 * tenant id in the token is the single source of truth for which tenant's data
 * a request may touch — it is signed, so a client cannot tamper with it.
 *
 * The signing secret MUST be set via CANARY_JWT_SECRET in any real deployment.
 * The default here is for local dev only and is intentionally obvious.
 *
 * @author Saamarth Attray
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long ttlSeconds;

    public JwtService(
        @Value("${canary.jwt.secret:dev-only-change-me-this-secret-must-be-32+chars-long}") String secret,
        @Value("${canary.jwt.ttl-seconds:86400}") long ttlSeconds
    ) {
        // HS256 needs a key of at least 256 bits (32 bytes). Pad if a short dev secret is supplied.
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            byte[] padded = new byte[32];
            System.arraycopy(bytes, 0, padded, 0, bytes.length);
            for (int i = bytes.length; i < 32; i++) padded[i] = (byte) '0';
            bytes = padded;
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(String userId, String tenantId, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(userId)
            .claim("tenantId", tenantId)
            .claim("role", role)
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(ttlSeconds, ChronoUnit.SECONDS)))
            .signWith(key)
            .compact();
    }

    /** Parse + verify a token. Returns empty if invalid, expired, or tampered. */
    public Optional<AuthPrincipal> verify(String token) {
        try {
            Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
            return Optional.of(new AuthPrincipal(
                claims.getSubject(),
                claims.get("tenantId", String.class),
                claims.get("role", String.class)
            ));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public long ttlSeconds() {
        return ttlSeconds;
    }
}
