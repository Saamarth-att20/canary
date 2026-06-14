package dev.canary.backend.repository.local;

import dev.canary.backend.dto.HourlyActivityPoint;
import dev.canary.backend.model.RiskScore;
import dev.canary.backend.repository.RiskScoreRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.IntStream;

/**
 * In-memory {@link RiskScoreRepository}. Hourly activity is synthesized from a
 * deterministic seed for the {@code local} profile demo.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("local")
public class InMemoryRiskScoreRepository implements RiskScoreRepository {

    private final Map<String, ConcurrentLinkedQueue<RiskScore>> byKey = new ConcurrentHashMap<>();

    @Override
    public void save(RiskScore score) {
        byKey.computeIfAbsent(key(score.getTenantId(), score.getServiceId()),
            k -> new ConcurrentLinkedQueue<>()).add(score);
    }

    @Override
    public Optional<RiskScore> findLatest(String tenantId, String serviceId) {
        var queue = byKey.get(key(tenantId, serviceId));
        if (queue == null) return Optional.empty();
        return queue.stream().max(Comparator.comparing(RiskScore::getComputedAt));
    }

    @Override
    public List<RiskScore> findRange(String tenantId, String serviceId, Instant from, Instant to) {
        var queue = byKey.get(key(tenantId, serviceId));
        if (queue == null) return List.of();
        return queue.stream()
            .filter(r -> !r.getComputedAt().isBefore(from) && !r.getComputedAt().isAfter(to))
            .sorted(Comparator.comparing(RiskScore::getComputedAt))
            .toList();
    }

    @Override
    public List<HourlyActivityPoint> hourlyActivity(String tenantId, String serviceId) {
        // Synthetic per-service hourly activity. Seeded by serviceId so each service
        // has a stable but distinct shape across page loads.
        long seed = (tenantId + ":" + serviceId).hashCode();
        var rng = new java.util.Random(seed);
        List<HourlyActivityPoint> out = new ArrayList<>(24);
        IntStream.range(0, 24).forEach(h -> {
            boolean workHours = h >= 9 && h <= 18;
            int base = workHours ? 10 : 2;
            out.add(HourlyActivityPoint.builder()
                .hour(h)
                .commits(Math.max(0, base + rng.nextInt(8) - 2))
                .prs(Math.max(0, (workHours ? 2 : 0) + rng.nextInt(4) - 1))
                .reviews(Math.max(0, (workHours ? 3 : 0) + rng.nextInt(5) - 1))
                .build());
        });
        return out;
    }

    private String key(String tenantId, String serviceId) {
        return tenantId + "#" + serviceId;
    }
}
