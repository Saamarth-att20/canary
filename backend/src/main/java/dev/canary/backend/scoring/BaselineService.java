package dev.canary.backend.scoring;

import dev.canary.backend.model.RiskScore;
import dev.canary.backend.repository.RiskScoreRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Maintains the 14-day rolling per-factor baseline (mean + standard deviation)
 * used to z-score new feature vectors.
 *
 * The baseline is computed from historical {@link RiskScore} records — each one
 * captures the factor values at that point in time, which is exactly what we
 * want to baseline against. Computed on demand and cached for 10 minutes.
 *
 * For a brand-new service with no history, a neutral baseline (mean=0, stdDev=1)
 * is returned so the first few scores are dominated by raw factor levels rather
 * than by spurious z-scores against a nonexistent baseline.
 *
 * @author Saamarth Attray
 */
@Service
public class BaselineService {

    private static final java.time.Duration WINDOW = java.time.Duration.ofDays(14);
    private static final java.time.Duration CACHE_TTL = java.time.Duration.ofMinutes(10);

    private final RiskScoreRepository scoreRepo;
    private final FactorCatalog catalog;
    private final Map<String, CachedBaseline> cache = new java.util.concurrent.ConcurrentHashMap<>();

    public BaselineService(RiskScoreRepository scoreRepo, FactorCatalog catalog) {
        this.scoreRepo = scoreRepo;
        this.catalog = catalog;
    }

    public Baseline forService(String tenantId, String serviceId) {
        String key = tenantId + "#" + serviceId;
        CachedBaseline cached = cache.get(key);
        if (cached != null && cached.expiresAt.isAfter(Instant.now())) {
            return cached.baseline;
        }
        Baseline fresh = compute(tenantId, serviceId);
        cache.put(key, new CachedBaseline(fresh, Instant.now().plus(CACHE_TTL)));
        return fresh;
    }

    private Baseline compute(String tenantId, String serviceId) {
        Instant from = Instant.now().minus(WINDOW);
        List<RiskScore> history = scoreRepo.findRange(tenantId, serviceId, from, Instant.now());

        Map<String, Double> means = new HashMap<>();
        Map<String, Double> sds = new HashMap<>();

        for (String factorId : catalog.all().keySet()) {
            double[] values = history.stream()
                .flatMap(rs -> rs.getFactors().stream())
                .filter(f -> f.getFactorId().equals(factorId))
                .mapToDouble(FactorScore::getValue)
                .toArray();

            if (values.length < 3) {
                // Not enough history — neutral baseline. The scoring engine floors
                // stdDev at 1.0 already to avoid division blowups.
                means.put(factorId, 0.0);
                sds.put(factorId, 1.0);
                continue;
            }

            double mean = java.util.Arrays.stream(values).average().orElse(0.0);
            double variance = java.util.Arrays.stream(values)
                .map(v -> (v - mean) * (v - mean))
                .average().orElse(1.0);
            means.put(factorId, mean);
            sds.put(factorId, Math.sqrt(variance));
        }

        return Baseline.builder()
            .tenantId(tenantId)
            .serviceId(serviceId)
            .means(means)
            .stdDevs(sds)
            .build();
    }

    public void invalidate(String tenantId, String serviceId) {
        cache.remove(tenantId + "#" + serviceId);
    }

    private record CachedBaseline(Baseline baseline, Instant expiresAt) {}
}
