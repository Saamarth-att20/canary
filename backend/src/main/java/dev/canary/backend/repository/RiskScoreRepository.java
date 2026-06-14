package dev.canary.backend.repository;

import dev.canary.backend.dto.HourlyActivityPoint;
import dev.canary.backend.model.RiskScore;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence boundary for {@link RiskScore} snapshots.
 *
 * @author Saamarth Attray
 */
public interface RiskScoreRepository {

    void save(RiskScore score);

    Optional<RiskScore> findLatest(String tenantId, String serviceId);

    List<RiskScore> findRange(String tenantId, String serviceId, Instant from, Instant to);

    /** Build the 24-hour activity buckets used by the service detail page. */
    List<HourlyActivityPoint> hourlyActivity(String tenantId, String serviceId);
}
