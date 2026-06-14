package dev.canary.backend.persistence.postgres;

import dev.canary.backend.model.Alert;
import dev.canary.backend.persistence.jpa.AlertJpaRepository;
import dev.canary.backend.repository.AlertRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Postgres-backed {@link AlertRepository}.
 *
 * @author Saamarth Attray
 */
@Repository
@Profile("postgres")
public class PostgresAlertRepository implements AlertRepository {

    private final AlertJpaRepository jpa;

    public PostgresAlertRepository(AlertJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void save(Alert alert) {
        jpa.save(EntityMapper.toEntity(alert));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Alert> findOpen(String tenantId, String serviceId) {
        return jpa.findByTenantIdAndServiceIdAndResolvedFalse(tenantId, serviceId)
            .stream().map(EntityMapper::toModel).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Alert> findRecent(String tenantId, int limit) {
        return jpa.findByTenantIdOrderByTriggeredAtDesc(tenantId, PageRequest.of(0, limit))
            .stream().map(EntityMapper::toModel).toList();
    }
}
