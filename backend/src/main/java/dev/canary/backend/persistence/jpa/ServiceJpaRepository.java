package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.ServiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for services. Tenant-scoped.
 *
 * @author Saamarth Attray
 */
public interface ServiceJpaRepository extends JpaRepository<ServiceEntity, ServiceEntity.Key> {

    List<ServiceEntity> findByTenantId(String tenantId);

    Optional<ServiceEntity> findByTenantIdAndServiceId(String tenantId, String serviceId);
}
