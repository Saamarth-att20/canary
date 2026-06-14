package dev.canary.backend.persistence.entity;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.model.SignalType;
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
import java.util.Map;

/**
 * Persistent signal. Indexed on (tenant_id, service_id, timestamp) because the
 * feature extractor's hot query is "all signals for a service in a time window."
 *
 * Metadata is stored as JSONB — flexible per-source fields without schema churn.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(
    name = "signal",
    indexes = {
        @Index(name = "idx_signal_tenant_service_ts", columnList = "tenant_id, service_id, timestamp"),
        @Index(name = "idx_signal_tenant_ts", columnList = "tenant_id, timestamp")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SignalEntity {

    @Id
    @Column(name = "signal_id", length = 64)
    private String signalId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "service_id", length = 64)
    private String serviceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SignalSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 48)
    private SignalType type;

    @Column(length = 256)
    private String actor;

    @Column(length = 256)
    private String target;

    @Column(nullable = false)
    private Instant timestamp;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, String> metadata;
}
