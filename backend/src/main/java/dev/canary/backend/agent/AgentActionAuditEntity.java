package dev.canary.backend.agent;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/**
 * Immutable audit log for /v1/act. Never UPDATE or DELETE rows.
 * @author Saamarth Attray
 */
@Entity
@Table(name = "agent_action_audit")
@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class AgentActionAuditEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "api_key_id")
    private Long apiKeyId;

    @Column(name = "key_prefix", length = 16)
    private String keyPrefix;

    @Column(name = "action_type", nullable = false, length = 64)
    private String actionType;

    @Column(name = "service_id", length = 64)
    private String serviceId;

    @Column(name = "request_payload", nullable = false, columnDefinition = "jsonb")
    @Builder.Default
    private String requestPayload = "{}";

    @Column(name = "outcome", nullable = false, length = 32)
    private String outcome;

    @Column(name = "failure_reason", length = 512)
    private String failureReason;

    @Column(name = "executed_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant executedAt = Instant.now();

    public enum Outcome {
        SUCCESS, FAILED, REJECTED_SCOPE, REJECTED_RATE_LIMIT;
        public String value() { return this.name(); }
    }
}
