package dev.canary.backend.agent;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** @author Saamarth Attray */
@Repository
public interface AgentApiKeyRepository extends JpaRepository<AgentApiKeyEntity, Long> {

    List<AgentApiKeyEntity> findByTenantIdAndRevokedFalse(String tenantId);

    Optional<AgentApiKeyEntity> findByTenantIdAndKeyPrefix(String tenantId, String keyPrefix);

    List<AgentApiKeyEntity> findByTenantIdOrderByCreatedAtDesc(String tenantId);

    @Modifying
    @Query("UPDATE AgentApiKeyEntity k SET k.revoked=true, k.revokedAt=:revokedAt, k.revokedReason=:reason WHERE k.id=:id AND k.tenantId=:tenantId AND k.revoked=false")
    int revokeById(@Param("id") Long id, @Param("tenantId") String tenantId,
                   @Param("revokedAt") Instant revokedAt, @Param("reason") String reason);

    @Modifying
    @Query("UPDATE AgentApiKeyEntity k SET k.lastUsedAt=:lastUsedAt WHERE k.id=:id AND k.tenantId=:tenantId")
    int touchLastUsed(@Param("id") Long id, @Param("tenantId") String tenantId,
                      @Param("lastUsedAt") Instant lastUsedAt);
}
