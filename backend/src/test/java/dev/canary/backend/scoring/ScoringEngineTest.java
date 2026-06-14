package dev.canary.backend.scoring;

import dev.canary.backend.model.RiskScore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ScoringEngine}.
 *
 * @author Saamarth Attray
 */
class ScoringEngineTest {

    private ScoringEngine engine;
    private FactorCatalog catalog;

    @BeforeEach
    void setUp() {
        catalog = new FactorCatalog();
        engine = new ScoringEngine(catalog);
    }

    @Test
    void score_atBaseline_returnsApproximately50() {
        FeatureVector features = vectorAtBaseline();
        Baseline baseline = flatBaseline();

        RiskScore score = engine.score(features, baseline);

        // All factors at baseline => z = 0 => value = 50 => weighted sum = 50
        assertThat(score.getOverallScore()).isEqualTo(50);
        assertThat(score.getFactors()).hasSize(7);
        assertThat(score.getFactors()).allSatisfy(f -> {
            assertThat(f.getValue()).isEqualTo(50);
            assertThat(f.getZScore()).isEqualTo(0.0);
        });
    }

    @Test
    void score_twoSigmaAboveBaseline_pushesIntoAlarm() {
        Baseline baseline = flatBaseline();
        Map<String, Double> raw = new HashMap<>();
        // mean=10, stdDev=2 → 2σ above is 14 across all factors
        catalog.all().keySet().forEach(id -> raw.put(id, 14.0));

        FeatureVector features = FeatureVector.builder()
            .tenantId("t").serviceId("s")
            .computedAt(Instant.now())
            .features(raw).build();

        RiskScore score = engine.score(features, baseline);

        // Each factor at z=2 → value = clamp(50 + 36, 0, 100) = 86
        // weighted sum = 86 (weights sum to 1.0)
        assertThat(score.getOverallScore()).isBetween(85, 87);
        assertThat(score.getFactors()).allSatisfy(f -> assertThat(f.getZScore()).isEqualTo(2.0));
    }

    @Test
    void score_clamps_atZeroAndHundred() {
        Baseline baseline = flatBaseline();
        Map<String, Double> raw = new HashMap<>();
        // Push hard above: z = 100 → 50 + 1800 → clamps to 100
        catalog.all().keySet().forEach(id -> raw.put(id, 210.0));

        FeatureVector features = FeatureVector.builder()
            .tenantId("t").serviceId("s")
            .computedAt(Instant.now())
            .features(raw).build();

        RiskScore score = engine.score(features, baseline);

        assertThat(score.getOverallScore()).isEqualTo(100);
        assertThat(score.getFactors()).allSatisfy(f -> assertThat(f.getValue()).isEqualTo(100));
    }

    @Test
    void score_belowBaseline_clampsAtZero() {
        Baseline baseline = flatBaseline();
        Map<String, Double> raw = new HashMap<>();
        catalog.all().keySet().forEach(id -> raw.put(id, -200.0));

        FeatureVector features = FeatureVector.builder()
            .tenantId("t").serviceId("s")
            .computedAt(Instant.now())
            .features(raw).build();

        RiskScore score = engine.score(features, baseline);

        assertThat(score.getOverallScore()).isEqualTo(0);
        assertThat(score.getFactors()).allSatisfy(f -> assertThat(f.getValue()).isEqualTo(0));
    }

    @Test
    void score_weightsSum_toOne() {
        // Sanity check: if the catalog's weights ever drift the scoring breaks.
        double total = catalog.all().values().stream()
            .mapToDouble(FactorCatalog.FactorDef::getWeight)
            .sum();
        assertThat(total).isCloseTo(1.0, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void score_singleFactorSpike_otherFactorsHoldNearBaseline() {
        Baseline baseline = flatBaseline();
        Map<String, Double> raw = new HashMap<>();
        catalog.all().keySet().forEach(id -> raw.put(id, 10.0));
        // Only oncall_load (weight 0.20) spikes hard.
        raw.put("oncall_load", 18.0); // z = 4

        FeatureVector features = FeatureVector.builder()
            .tenantId("t").serviceId("s")
            .computedAt(Instant.now())
            .features(raw).build();

        RiskScore score = engine.score(features, baseline);

        // Other 6 factors at 50, oncall_load at clamp(50+72,0,100)=100
        // weighted = 50*(1-0.20) + 100*0.20 = 40 + 20 = 60
        assertThat(score.getOverallScore()).isBetween(59, 61);
    }

    // ─── Helpers ──────────────────────────────────────────────────────

    private Baseline flatBaseline() {
        Map<String, Double> means = new HashMap<>();
        Map<String, Double> sds = new HashMap<>();
        catalog.all().keySet().forEach(id -> {
            means.put(id, 10.0);
            sds.put(id, 2.0);
        });
        return Baseline.builder()
            .tenantId("t").serviceId("s")
            .means(means).stdDevs(sds).build();
    }

    private FeatureVector vectorAtBaseline() {
        Map<String, Double> raw = new HashMap<>();
        catalog.all().keySet().forEach(id -> raw.put(id, 10.0));
        return FeatureVector.builder()
            .tenantId("t").serviceId("s")
            .computedAt(Instant.now())
            .features(raw).build();
    }
}
