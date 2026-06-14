package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.AlertEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data repository for alerts. Tenant-scoped.
 *
 * @author Saamarth Attray
 */
public interface AlertJpaRepository extends JpaRepository<AlertEntity, String> {

    List<AlertEntity> findByTenantIdAndServiceIdAndResolvedFalse(String tenantId, String serviceId);

    List<AlertEntity> findByTenantIdOrderByTriggeredAtDesc(String tenantId, Pageable pageable);
}
