package dev.canary.backend.agent;

import dev.canary.backend.security.ApiKeyScope;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/**
 * JPA entity for the agent_api_keys table.
 * Raw key never stored — BCrypt hash only.
 * @author Saamarth Attray
 */
@Entity
@Table(name = "agent_api_keys")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class AgentApiKeyEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "label", nullable = false, length = 128)
    private String label;

    @Column(name = "key_hash", nullable = false, length = 72)
    private String keyHash;

    @Column(name = "key_prefix", nullable = false, length = 16)
    private String keyPrefix;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 16)
    @Builder.Default
    private ApiKeyScope scope = ApiKeyScope.READ;

    @Enumerated(EnumType.STRING)
    @Column(name = "rate_tier", nullable = false, length = 16)
    @Builder.Default
    private RateTier rateTier = RateTier.STANDARD;

    @Column(name = "revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_reason", length = 256)
    private String revokedReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    public enum RateTier { STANDARD, ELEVATED, UNLIMITED }
}
