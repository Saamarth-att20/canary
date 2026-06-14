package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.TenantEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data repository for tenants.
 *
 * @author Saamarth Attray
 */
public interface TenantJpaRepository extends JpaRepository<TenantEntity, String> {

    List<TenantEntity> findByActiveTrue();
}
