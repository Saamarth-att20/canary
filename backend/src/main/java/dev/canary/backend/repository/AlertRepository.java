package dev.canary.backend.repository;

import dev.canary.backend.model.Alert;

import java.util.List;

/**
 * Persistence boundary for {@link Alert}.
 *
 * @author Saamarth Attray
 */
public interface AlertRepository {

    void save(Alert alert);

    /** Open (unresolved) alerts for a service. Used by the dedupe logic. */
    List<Alert> findOpen(String tenantId, String serviceId);

    /** Most recent alerts for the tenant, newest first. */
    List<Alert> findRecent(String tenantId, int limit);
}
