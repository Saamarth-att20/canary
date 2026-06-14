package dev.canary.backend.persistence.postgres;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.ServiceMappingEntity;
import dev.canary.backend.persistence.jpa.ServiceMappingJpaRepository;
import dev.canary.backend.repository.ServiceMappingRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Postgres-backed {@link ServiceMappingRepository}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("postgres")
public class PostgresServiceMappingRepository implements ServiceMappingRepository {

    private final ServiceMappingJpaRepository jpa;

    public PostgresServiceMappingRepository(ServiceMappingJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void register(String tenantId, SignalSource source, String externalId, String serviceId) {
        jpa.save(ServiceMappingEntity.builder()
            .tenantId(tenantId).source(source).externalId(externalId).serviceId(serviceId).build());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> findServiceId(String tenantId, SignalSource source, String externalId) {
        return jpa.findByTenantIdAndSourceAndExternalId(tenantId, source, externalId)
            .map(ServiceMappingEntity::getServiceId);
    }
}
