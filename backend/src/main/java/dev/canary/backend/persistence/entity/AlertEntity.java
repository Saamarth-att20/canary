package dev.canary.backend.persistence.entity;

import dev.canary.backend.model.RiskBand;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

/**
 * Persistent alert. Indexed on (tenant_id, resolved, triggered_at) for the two
 * dashboard queries: open alerts for a service, and recent alerts for a tenant.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(
    name = "alert",
    indexes = {
        @Index(name = "idx_alert_tenant_resolved", columnList = "tenant_id, resolved"),
        @Index(name = "idx_alert_tenant_triggered", columnList = "tenant_id, triggered_at"),
        @Index(name = "idx_alert_service", columnList = "tenant_id, service_id, resolved")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertEntity {

    @Id
    @Column(name = "alert_id", length = 64)
    private String alertId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "service_id", nullable = false, length = 64)
    private String serviceId;

    @Column(name = "service_name", length = 256)
    private String serviceName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RiskBand severity;

    @Column(nullable = false)
    private int score;

    @Column(name = "triggered_at", nullable = false)
    private Instant triggeredAt;

    @Column(nullable = false)
    private boolean resolved;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(length = 512)
    private String summary;

    @Column(columnDefinition = "text")
    private String explanation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "factor_ids", columnDefinition = "jsonb")
    private List<String> factorIds;
}
