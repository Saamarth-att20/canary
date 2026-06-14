package dev.canary.backend.billing;

import dev.canary.backend.exception.PlanLimitException;
import dev.canary.backend.persistence.jpa.IntegrationJpaRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Enforces plan limits at the point of action. Called before creating a service
 * or connecting an integration; throws {@link PlanLimitException} (→ HTTP 402) if
 * the action would exceed the tenant's plan.
 *
 * Postgres-only. In the local demo there are no plans, so no limits apply.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class PlanLimitService {

    private final SubscriptionService subscriptions;
    private final ServiceMetaRepository services;
    private final IntegrationJpaRepository integrations;

    public PlanLimitService(
        SubscriptionService subscriptions,
        ServiceMetaRepository services,
        IntegrationJpaRepository integrations
    ) {
        this.subscriptions = subscriptions;
        this.services = services;
        this.integrations = integrations;
    }

    public void checkCanAddIntegration(String tenantId) {
        Plan plan = subscriptions.planFor(tenantId);
        int limit = plan.maxIntegrations();
        if (plan.isUnlimited(limit)) return;
        int current = integrations.findByTenantId(tenantId).size();
        if (current >= limit) {
            throw new PlanLimitException(String.format(
                "Your %s plan allows %d integration%s. Upgrade to connect more.",
                plan.displayName(), limit, limit == 1 ? "" : "s"));
        }
    }

    public void checkCanAddService(String tenantId) {
        Plan plan = subscriptions.planFor(tenantId);
        int limit = plan.maxServices();
        if (plan.isUnlimited(limit)) return;
        int current = services.findAllForTenant(tenantId).size();
        if (current >= limit) {
            throw new PlanLimitException(String.format(
                "Your %s plan allows %d services. Upgrade to add more.",
                plan.displayName(), limit));
        }
    }
}
