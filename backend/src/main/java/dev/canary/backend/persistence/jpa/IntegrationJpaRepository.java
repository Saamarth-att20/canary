package dev.canary.backend.persistence.jpa;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.IntegrationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for integrations. Tenant-scoped.
 *
 * @author Saamarth Attray
 */
public interface IntegrationJpaRepository
        extends JpaRepository<IntegrationEntity, IntegrationEntity.Key> {

    List<IntegrationEntity> findByTenantId(String tenantId);

    Optional<IntegrationEntity> findByTenantIdAndSource(String tenantId, SignalSource source);
}
