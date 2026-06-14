package dev.canary.backend.model;

import dev.canary.backend.scoring.FactorScore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * A single risk-score snapshot for a service at a point in time.
 * Persisted to the RiskScores table.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskScore {
    private String tenantId;
    private String serviceId;
    private Instant computedAt;
    private int overallScore;
    private List<FactorScore> factors;
}
