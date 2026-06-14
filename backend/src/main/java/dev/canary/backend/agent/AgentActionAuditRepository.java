package dev.canary.backend.agent;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/** @author Saamarth Attray */
@Repository
public interface AgentActionAuditRepository extends JpaRepository<AgentActionAuditEntity, Long> {

    List<AgentActionAuditEntity> findByTenantIdOrderByExecutedAtDesc(String tenantId);

    List<AgentActionAuditEntity> findByTenantIdAndServiceIdOrderByExecutedAtDesc(String tenantId, String serviceId);

    List<AgentActionAuditEntity> findByTenantIdAndApiKeyIdOrderByExecutedAtDesc(String tenantId, Long apiKeyId);

    @Query("SELECT a FROM AgentActionAuditEntity a WHERE a.tenantId=:tenantId AND a.executedAt>=:from AND a.executedAt<=:to ORDER BY a.executedAt DESC")
    List<AgentActionAuditEntity> findByTenantIdAndTimeRange(@Param("tenantId") String tenantId,
                                                             @Param("from") Instant from, @Param("to") Instant to);
}
