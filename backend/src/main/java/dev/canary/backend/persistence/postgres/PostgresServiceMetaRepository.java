package dev.canary.backend.persistence.postgres;

import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.persistence.jpa.ServiceJpaRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Postgres-backed {@link ServiceMetaRepository}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("postgres")
public class PostgresServiceMetaRepository implements ServiceMetaRepository {

    private final ServiceJpaRepository jpa;

    public PostgresServiceMetaRepository(ServiceJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceMeta> findAllForTenant(String tenantId) {
        return jpa.findByTenantId(tenantId).stream().map(EntityMapper::toModel).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ServiceMeta> findOne(String tenantId, String serviceId) {
        return jpa.findByTenantIdAndServiceId(tenantId, serviceId).map(EntityMapper::toModel);
    }

    @Override
    @Transactional
    public void save(ServiceMeta meta) {
        jpa.save(EntityMapper.toEntity(meta));
    }
}
