package dev.canary.backend.persistence.postgres;

import dev.canary.backend.dto.HourlyActivityPoint;
import dev.canary.backend.model.RiskScore;
import dev.canary.backend.persistence.jpa.RiskScoreJpaRepository;
import dev.canary.backend.persistence.jpa.SignalJpaRepository;
import dev.canary.backend.repository.RiskScoreRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Postgres-backed {@link RiskScoreRepository}.
 *
 * Hourly activity is computed from the last 24h of signals for the service —
 * unlike the in-memory dev version, this reflects real ingested data.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("postgres")
public class PostgresRiskScoreRepository implements RiskScoreRepository {

    private final RiskScoreJpaRepository jpa;
    private final SignalJpaRepository signalJpa;

    public PostgresRiskScoreRepository(RiskScoreJpaRepository jpa, SignalJpaRepository signalJpa) {
        this.jpa = jpa;
        this.signalJpa = signalJpa;
    }

    @Override
    @Transactional
    public void save(RiskScore score) {
        jpa.save(EntityMapper.toEntity(score));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RiskScore> findLatest(String tenantId, String serviceId) {
        return jpa.findByTenantIdAndServiceIdOrderByComputedAtDesc(tenantId, serviceId, PageRequest.of(0, 1))
            .stream().findFirst().map(EntityMapper::toModel);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RiskScore> findRange(String tenantId, String serviceId, Instant from, Instant to) {
        return jpa.findByTenantIdAndServiceIdAndComputedAtBetweenOrderByComputedAtAsc(tenantId, serviceId, from, to)
            .stream().map(EntityMapper::toModel).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<HourlyActivityPoint> hourlyActivity(String tenantId, String serviceId) {
        Instant now = Instant.now();
        Instant from = now.minus(24, ChronoUnit.HOURS);
        var signals = signalJpa.findByTenantIdAndServiceIdAndTimestampBetween(tenantId, serviceId, from, now);

        int[] commits = new int[24], prs = new int[24], reviews = new int[24];
        for (var s : signals) {
            int hour = s.getTimestamp().atZone(ZoneOffset.UTC).getHour();
            switch (s.getType()) {
                case GITHUB_COMMIT -> commits[hour]++;
                case GITHUB_PR_OPENED, GITHUB_PR_MERGED -> prs[hour]++;
                case GITHUB_PR_REVIEW -> reviews[hour]++;
                default -> { /* other signal types don't contribute to the activity chart */ }
            }
        }

        List<HourlyActivityPoint> out = new ArrayList<>(24);
        for (int h = 0; h < 24; h++) {
            out.add(HourlyActivityPoint.builder()
                .hour(h).commits(commits[h]).prs(prs[h]).reviews(reviews[h]).build());
        }
        return out;
    }
}
