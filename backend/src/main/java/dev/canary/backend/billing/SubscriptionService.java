package dev.canary.backend.billing;

import dev.canary.backend.persistence.entity.SubscriptionEntity;
import dev.canary.backend.persistence.jpa.SubscriptionJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Reads and updates a tenant's subscription. Every tenant has one; if none exists
 * yet, the tenant is treated as FREE (and a row is lazily created on first write).
 *
 * Postgres-only — subscriptions need persistence. The local demo profile has no
 * billing and treats everything as unlimited.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class SubscriptionService {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

    private final SubscriptionJpaRepository repo;

    public SubscriptionService(SubscriptionJpaRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public Plan planFor(String tenantId) {
        return repo.findById(tenantId).map(SubscriptionEntity::getPlan).orElse(Plan.FREE);
    }

    @Transactional(readOnly = true)
    public Optional<SubscriptionEntity> get(String tenantId) {
        return repo.findById(tenantId);
    }

    /** Create the default FREE subscription for a new tenant. */
    @Transactional
    public SubscriptionEntity initFree(String tenantId) {
        if (repo.existsById(tenantId)) return repo.findById(tenantId).orElseThrow();
        SubscriptionEntity sub = SubscriptionEntity.builder()
            .tenantId(tenantId)
            .plan(Plan.FREE)
            .status("ACTIVE")
            .updatedAt(Instant.now())
            .build();
        return repo.save(sub);
    }

    /** Set the plan directly (manual billing mode, or admin override). */
    @Transactional
    public SubscriptionEntity setPlan(String tenantId, Plan plan, String status) {
        SubscriptionEntity sub = repo.findById(tenantId).orElseGet(() ->
            SubscriptionEntity.builder().tenantId(tenantId).build());
        sub.setPlan(plan);
        sub.setStatus(status == null ? "ACTIVE" : status);
        sub.setUpdatedAt(Instant.now());
        log.info("Plan set: tenant={} plan={} status={}", tenantId, plan, sub.getStatus());
        return repo.save(sub);
    }

    /** Update from a Stripe event. Links the Stripe ids and applies the plan. */
    @Transactional
    public void applyStripeSubscription(
        String tenantId, String customerId, String subscriptionId,
        Plan plan, String status, Instant periodEnd
    ) {
        SubscriptionEntity sub = repo.findById(tenantId).orElseGet(() ->
            SubscriptionEntity.builder().tenantId(tenantId).build());
        sub.setPlan(plan);
        sub.setStatus(status);
        sub.setStripeCustomerId(customerId);
        sub.setStripeSubscriptionId(subscriptionId);
        sub.setCurrentPeriodEnd(periodEnd);
        sub.setUpdatedAt(Instant.now());
        repo.save(sub);
        log.info("Stripe subscription applied: tenant={} plan={} status={}", tenantId, plan, status);
    }

    @Transactional(readOnly = true)
    public Optional<SubscriptionEntity> findByStripeCustomer(String customerId) {
        return repo.findByStripeCustomerId(customerId);
    }
}
