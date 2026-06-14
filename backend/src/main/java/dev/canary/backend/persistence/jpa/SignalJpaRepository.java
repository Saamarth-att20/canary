package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.SignalEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/**
 * Spring Data repository for signals.
 *
 * Every finder is scoped by {@code tenantId} — there is intentionally no method
 * that returns rows across tenants. This is the data-layer half of tenant isolation.
 *
 * @author Saamarth Attray
 */
public interface SignalJpaRepository extends JpaRepository<SignalEntity, String> {

    List<SignalEntity> findByTenantIdAndServiceIdAndTimestampBetween(
        String tenantId, String serviceId, Instant from, Instant to);

    long countByTenantIdAndTimestampAfter(String tenantId, Instant since);

    List<dev.canary.backend.persistence.entity.SignalEntity>
        findByTenantIdAndServiceIdAndTypeAndTimestampAfter(
            String tenantId, String serviceId,
            dev.canary.backend.model.SignalType type, Instant since);

    @Query("select max(s.timestamp) from SignalEntity s where s.tenantId = :tenantId")
    Instant findMaxTimestamp(@Param("tenantId") String tenantId);
}
