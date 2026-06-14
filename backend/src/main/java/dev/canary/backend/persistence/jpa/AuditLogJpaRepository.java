package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.AuditLogEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spring Data repository for audit records. Tenant-scoped.
 *
 * @author Saamarth Attray
 */
public interface AuditLogJpaRepository extends JpaRepository<AuditLogEntity, String> {

    List<AuditLogEntity> findByTenantIdOrderByCreatedAtDesc(String tenantId, Pageable pageable);
}
