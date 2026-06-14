package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.RiskScoreEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

/**
 * Spring Data repository for risk-score snapshots. Tenant-scoped throughout.
 *
 * @author Saamarth Attray
 */
public interface RiskScoreJpaRepository extends JpaRepository<RiskScoreEntity, String> {

    List<RiskScoreEntity> findByTenantIdAndServiceIdOrderByComputedAtDesc(
        String tenantId, String serviceId, Pageable pageable);

    List<RiskScoreEntity> findByTenantIdAndServiceIdAndComputedAtBetweenOrderByComputedAtAsc(
        String tenantId, String serviceId, Instant from, Instant to);
}
