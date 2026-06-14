package dev.canary.backend.persistence.jpa;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.ServiceMappingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for service mappings. Tenant-scoped.
 *
 * @author Saamarth Attray
 */
public interface ServiceMappingJpaRepository
        extends JpaRepository<ServiceMappingEntity, ServiceMappingEntity.Key> {

    Optional<ServiceMappingEntity> findByTenantIdAndSourceAndExternalId(
        String tenantId, SignalSource source, String externalId);

    List<ServiceMappingEntity> findByTenantId(String tenantId);

    List<ServiceMappingEntity> findByTenantIdAndSource(String tenantId, SignalSource source);
}
