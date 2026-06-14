package dev.canary.backend.persistence.entity;

import dev.canary.backend.scoring.FactorScore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Persistent risk-score snapshot. The factor breakdown is stored as JSONB rather
 * than a child table — it's always read and written as a unit with the score, so
 * a join would only add cost.
 *
 * Indexed on (tenant_id, service_id, computed_at) for the "latest score" and
 * "score history" queries.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(
    name = "risk_score",
    indexes = {
        @Index(name = "idx_score_tenant_service_ts", columnList = "tenant_id, service_id, computed_at")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskScoreEntity {

    @Id
    @Column(name = "id", length = 80)
    private String id;  // tenantId#serviceId#computedAtEpochMillis

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "service_id", nullable = false, length = 64)
    private String serviceId;

    @Column(name = "computed_at", nullable = false)
    private Instant computedAt;

    @Column(name = "overall_score", nullable = false)
    private int overallScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<FactorScore> factors;
}
