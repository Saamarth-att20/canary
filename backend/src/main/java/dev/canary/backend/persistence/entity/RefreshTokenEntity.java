package dev.canary.backend.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A refresh token, stored as a SHA-256 hash (never plaintext). Lets access tokens
 * be short-lived while the user stays signed in: the client exchanges a valid
 * refresh token for a new access token.
 *
 * Tokens are single-use and rotated — using one issues a new one and revokes the
 * old (detects token theft / replay).
 *
 * @author Saamarth Attray
 */
@Entity
@Table(
    name = "refresh_token",
    indexes = { @Index(name = "idx_refresh_token_hash", columnList = "token_hash", unique = true) }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefreshTokenEntity {

    @Id
    @Column(name = "token_id", length = 64)
    private String tokenId;

    /** SHA-256 of the opaque token value. The raw token is never stored. */
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean revoked;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
