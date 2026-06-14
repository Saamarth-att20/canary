package dev.canary.backend.audit;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * No-op audit service for the local demo profile (no database to write to).
 *
 * @author Saamarth Attray
 */
@Service
@Profile("local")
public class NoopAuditService implements AuditService {

    @Override
    public void record(String tenantId, String actorUserId, String action,
                       String target, String outcome, String ipAddress) {
        // intentionally does nothing in the local demo
    }
}
