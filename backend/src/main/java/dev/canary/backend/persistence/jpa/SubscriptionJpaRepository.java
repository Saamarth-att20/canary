package dev.canary.backend.persistence.jpa;

import dev.canary.backend.persistence.entity.SubscriptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data repository for subscriptions. Tenant-scoped (tenant id is the PK).
 *
 * @author Saamarth Attray
 */
public interface SubscriptionJpaRepository extends JpaRepository<SubscriptionEntity, String> {

    Optional<SubscriptionEntity> findByStripeCustomerId(String stripeCustomerId);

    Optional<SubscriptionEntity> findByStripeSubscriptionId(String stripeSubscriptionId);
}
