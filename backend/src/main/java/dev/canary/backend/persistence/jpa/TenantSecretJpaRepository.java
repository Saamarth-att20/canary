package dev.canary.backend.persistence.jpa;

import dev.canary.backend.model.SignalSource;
import dev.canary.backend.persistence.entity.TenantSecretEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data repository for per-tenant webhook secrets.
 *
 * @author Saamarth Attray
 */
public interface TenantSecretJpaRepository
        extends JpaRepository<TenantSecretEntity, TenantSecretEntity.Key> {

    Optional<TenantSecretEntity> findByTenantIdAndSource(String tenantId, SignalSource source);
}
