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
 * An append-only audit record of a security-relevant event (login, plan change,
 * integration connect/disconnect, secret rotation, etc.).
 *
 * Scoped by tenant and indexed for the "recent activity for my org" query that
 * security-conscious buyers expect to see.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(
    name = "audit_log",
    indexes = {
        @Index(name = "idx_audit_tenant_ts", columnList = "tenant_id, created_at")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogEntity {

    @Id
    @Column(name = "audit_id", length = 64)
    private String auditId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    /** The acting user id, or null for system/anonymous events. */
    @Column(name = "actor_user_id", length = 64)
    private String actorUserId;

    /** Short machine-readable action, e.g. AUTH_LOGIN, INTEGRATION_CONNECT. */
    @Column(nullable = false, length = 48)
    private String action;

    /** Optional target the action applied to (e.g. "GITHUB", a service id). */
    @Column(length = 256)
    private String target;

    /** Outcome: SUCCESS or FAILURE. */
    @Column(nullable = false, length = 16)
    private String outcome;

    /** Best-effort source IP, for security review. */
    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
