package dev.canary.backend.persistence.entity;

import dev.canary.backend.billing.Plan;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A tenant's subscription. One row per tenant.
 *
 * Holds the current {@link Plan}, status, and (when Stripe billing is enabled)
 * the Stripe customer + subscription ids that link this tenant to Stripe.
 *
 * In manual billing mode the Stripe fields stay null and the plan is set directly.
 *
 * @author Saamarth Attray
 */
@Entity
@Table(name = "subscription")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionEntity {

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Plan plan;

    /** ACTIVE, PAST_DUE, CANCELED, TRIALING. */
    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "stripe_customer_id", length = 64)
    private String stripeCustomerId;

    @Column(name = "stripe_subscription_id", length = 64)
    private String stripeSubscriptionId;

    /** When the current paid period ends (from Stripe), if applicable. */
    @Column(name = "current_period_end")
    private Instant currentPeriodEnd;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
