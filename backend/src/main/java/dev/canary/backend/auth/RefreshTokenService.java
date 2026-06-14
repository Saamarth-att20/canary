package dev.canary.backend.auth;

import dev.canary.backend.exception.BadRequestException;
import dev.canary.backend.persistence.entity.RefreshTokenEntity;
import dev.canary.backend.persistence.jpa.RefreshTokenJpaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

/**
 * Issues and rotates refresh tokens.
 *
 * The raw token is a 32-byte random value returned to the client once; only its
 * SHA-256 hash is stored. On refresh the presented token is hashed and matched;
 * a valid token is consumed (revoked) and a new one issued — rotation, so a stolen
 * token is single-use and its reuse is detectable.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenJpaRepository repo;
    private final long ttlDays;

    public RefreshTokenService(
        RefreshTokenJpaRepository repo,
        @Value("${canary.jwt.refresh-ttl-days:30}") long ttlDays
    ) {
        this.repo = repo;
        this.ttlDays = ttlDays;
    }

    public record IssuedToken(String rawToken, Instant expiresAt) {}

    /** Issue a fresh refresh token for a user. Returns the raw value (shown once). */
    @Transactional
    public IssuedToken issue(String userId, String tenantId) {
        String raw = randomToken();
        Instant expires = Instant.now().plus(ttlDays, ChronoUnit.DAYS);
        repo.save(RefreshTokenEntity.builder()
            .tokenId("rt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20))
            .tokenHash(sha256(raw))
            .userId(userId)
            .tenantId(tenantId)
            .expiresAt(expires)
            .revoked(false)
            .createdAt(Instant.now())
            .build());
        return new IssuedToken(raw, expires);
    }

    /**
     * Validate + rotate. Returns the owning token entity (for identity) and issues
     * a replacement, revoking the presented one. Throws if invalid/expired/revoked.
     */
    @Transactional
    public RotationResult rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("Missing refresh token.");
        }
        RefreshTokenEntity existing = repo.findByTokenHash(sha256(rawToken))
            .orElseThrow(() -> new BadRequestException("Invalid refresh token."));

        if (existing.isRevoked()) {
            // Reuse of an already-rotated token: revoke the whole family as a
            // theft-mitigation and force re-login.
            repo.revokeAllForUser(existing.getUserId());
            throw new BadRequestException("Refresh token already used. Please sign in again.");
        }
        if (existing.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Refresh token expired. Please sign in again.");
        }

        existing.setRevoked(true);
        repo.save(existing);

        IssuedToken next = issue(existing.getUserId(), existing.getTenantId());
        return new RotationResult(existing.getUserId(), existing.getTenantId(), next);
    }

    @Transactional
    public void revokeAllForUser(String userId) {
        repo.revokeAllForUser(userId);
    }

    public record RotationResult(String userId, String tenantId, IssuedToken next) {}

    private String randomToken() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte x : d) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
