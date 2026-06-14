package dev.canary.backend.service;

import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.repository.ServiceMappingRepository;
import org.springframework.stereotype.Component;

/**
 * Resolves a signal to its owning service.
 *
 * Each integration provides different hints:
 *  - GitHub:    repository name → service mapping
 *  - Jira:      project key / component → service mapping
 *  - PagerDuty: service id is given explicitly in the payload
 *  - Slack:     channel id → service mapping (or "platform" for cross-cutting channels)
 *
 * Unmapped signals are bucketed under {@code unassigned} so they remain searchable
 * but don't pollute any service's score. Tenants can re-bucket them from the admin UI.
 *
 * @author Saamarth Attray
 */
@Component
public class ServiceResolver {

    private final ServiceMappingRepository mappings;

    public ServiceResolver(ServiceMappingRepository mappings) {
        this.mappings = mappings;
    }

    public String resolveServiceId(String tenantId, SignalSource source, Signal signal) {
        // The hint is source-dependent. {@code target} carries the GitHub repo, Jira
        // project, PagerDuty service id, or Slack channel — whichever the parser set.
        String hint = signal.getTarget();
        if (hint == null || hint.isBlank()) return "unassigned";

        return mappings.findServiceId(tenantId, source, hint)
            .orElse("unassigned");
    }
}
