package dev.canary.backend.repository;

import dev.canary.backend.model.SignalSource;

import java.util.Optional;

/**
 * Maps an external identifier (GitHub repo, Jira project, PagerDuty service,
 * Slack channel) to the canonical Canary service id, within a tenant.
 *
 * @author Saamarth Attray
 */
public interface ServiceMappingRepository {

    /** Register (or overwrite) a mapping from an external id to a Canary service. */
    void register(String tenantId, SignalSource source, String externalId, String serviceId);

    Optional<String> findServiceId(String tenantId, SignalSource source, String externalId);
}
