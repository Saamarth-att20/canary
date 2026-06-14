package dev.canary.backend.service;

import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks the set of known tenants. The {@link ScoringScheduler} uses this to
 * iterate; webhooks register the tenant on first touch.
 *
 * In production this is backed by a Tenants DynamoDB table; the in-memory
 * implementation here is the simplest thing that works for local dev.
 *
 * @author Saamarth Attray
 */
@Component
public class TenantDirectory {

    private final Set<String> tenants = ConcurrentHashMap.newKeySet();

    public void register(String tenantId) {
        if (tenantId != null && !tenantId.isBlank()) tenants.add(tenantId);
    }

    public Set<String> allTenants() {
        return Set.copyOf(tenants);
    }
}
