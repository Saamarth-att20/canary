package dev.canary.backend.scoring;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Per-service rolling baseline: mean + standard deviation for each factor over the
 * trailing 14 days. Used to compute z-scores in {@link ScoringEngine}.
 *
 * A team that always commits at midnight isn't anomalous — the baseline is what
 * makes the scoring system tolerant of legitimate variation across teams.
 *
 * @author Saamarth Attray
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Baseline {
    private String tenantId;
    private String serviceId;
    private Map<String, Double> means;
    private Map<String, Double> stdDevs;

    public double mean(String factorId) {
        return means.getOrDefault(factorId, 0.0);
    }

    public double stdDev(String factorId) {
        // Floor at 1.0 to avoid divide-by-zero on services with little history.
        return Math.max(stdDevs.getOrDefault(factorId, 1.0), 1.0);
    }
}
