package dev.canary.backend.audit;

import dev.canary.backend.persistence.entity.AuditLogEntity;
import dev.canary.backend.persistence.jpa.AuditLogJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Postgres audit service. Writes append-only records.
 *
 * Each write runs in its own REQUIRES_NEW transaction and swallows failures: an
 * auditing problem must never roll back or break the action being audited.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class PostgresAuditService implements AuditService {

    private static final Logger log = LoggerFactory.getLogger(PostgresAuditService.class);

    private final AuditLogJpaRepository repo;

    public PostgresAuditService(AuditLogJpaRepository repo) {
        this.repo = repo;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String tenantId, String actorUserId, String action,
                       String target, String outcome, String ipAddress) {
        try {
            repo.save(AuditLogEntity.builder()
                .auditId("au_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20))
                .tenantId(tenantId)
                .actorUserId(actorUserId)
                .action(action)
                .target(target)
                .outcome(outcome)
                .ipAddress(ipAddress)
                .createdAt(Instant.now())
                .build());
        } catch (Exception e) {
            // Never let auditing break the primary flow.
            log.warn("Failed to write audit record: action={} tenant={}", action, tenantId, e);
        }
    }
}
