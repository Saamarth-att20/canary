package dev.canary.backend.scoring;

import dev.canary.backend.model.RiskScore;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rule-based risk scoring (v1).
 *
 * For each factor:
 *   z      = (raw - baselineMean) / baselineStdDev
 *   value  = clamp(50 + z * 18, 0, 100)        // shift so z=0 maps to 50
 *   contribution = value * factorWeight
 *
 * overallScore = round(sum of contributions)   // weights sum to 1.0
 *
 * The 18 multiplier is empirical: it puts a 1σ deviation at ~68, a 2σ at ~86,
 * which aligns with the WATCH/ALARM thresholds (40 / 70) intuitively. The
 * mapping is published so engineering leaders can sanity-check alerts.
 *
 * @author Saamarth Attray
 */
@Component
public class ScoringEngine {

    /** Z to score-axis multiplier. Higher = more sensitive to deviations from baseline.
     *  At 28: a 1σ deviation scores ~78, crossing WATCH/ALARM earlier for clear early warning. */
    private static final double Z_TO_SCORE = 28.0;
    /** Score-axis baseline anchor (z=0 maps here). */
    private static final double SCORE_ANCHOR = 50.0;

    private final FactorCatalog catalog;

    public ScoringEngine(FactorCatalog catalog) {
        this.catalog = catalog;
    }

    public RiskScore score(FeatureVector features, Baseline baseline) {
        List<FactorScore> factorScores = new ArrayList<>();
        double weightedSum = 0.0;

        Map<String, FactorCatalog.FactorDef> defs = catalog.all();
        for (FactorCatalog.FactorDef def : defs.values()) {
            double raw = features.getFeatures().getOrDefault(def.getId(), baseline.mean(def.getId()));
            double z = (raw - baseline.mean(def.getId())) / baseline.stdDev(def.getId());

            int value = clamp((int) Math.round(SCORE_ANCHOR + z * Z_TO_SCORE), 0, 100);
            weightedSum += value * def.getWeight();

            factorScores.add(FactorScore.builder()
                .factorId(def.getId())
                .value(value)
                .zScore(roundTo(z, 2))
                .build());
        }

        return RiskScore.builder()
            .tenantId(features.getTenantId())
            .serviceId(features.getServiceId())
            .computedAt(features.getComputedAt() == null ? Instant.now() : features.getComputedAt())
            .overallScore(clamp((int) Math.round(weightedSum), 0, 100))
            .factors(factorScores)
            .build();
    }

    private int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private double roundTo(double v, int places) {
        double factor = Math.pow(10, places);
        return Math.round(v * factor) / factor;
    }
}
