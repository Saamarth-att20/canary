package dev.canary.backend.audit;

/**
 * Records security-relevant events to the audit trail.
 *
 * Implemented under {@code postgres}; a no-op bean is provided for {@code local}
 * so call sites don't need to null-check. Keep calls cheap and never let auditing
 * failure break the primary action.
 *
 * @author Saamarth Attray
 */
public interface AuditService {

    void record(String tenantId, String actorUserId, String action,
                String target, String outcome, String ipAddress);

    /** Convenience for successful actions. */
    default void success(String tenantId, String actorUserId, String action, String target, String ip) {
        record(tenantId, actorUserId, action, target, "SUCCESS", ip);
    }

    /** Convenience for failed actions. */
    default void failure(String tenantId, String actorUserId, String action, String target, String ip) {
        record(tenantId, actorUserId, action, target, "FAILURE", ip);
    }
}
