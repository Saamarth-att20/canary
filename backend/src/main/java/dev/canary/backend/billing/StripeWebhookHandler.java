package dev.canary.backend.billing;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.Subscription;
import com.stripe.net.Webhook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Processes inbound Stripe webhook events. Stripe is the source of truth for paid
 * subscription state, so these events — not the checkout redirect — are what
 * actually flip a tenant's plan.
 *
 * The signature is verified against the webhook signing secret; an unverified
 * payload is rejected (anyone could POST fake events otherwise).
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class StripeWebhookHandler {

    private static final Logger log = LoggerFactory.getLogger(StripeWebhookHandler.class);

    private final SubscriptionService subscriptions;
    private final String webhookSecret;

    public StripeWebhookHandler(
        SubscriptionService subscriptions,
        @Value("${canary.stripe.webhook-secret:}") String webhookSecret
    ) {
        this.subscriptions = subscriptions;
        this.webhookSecret = webhookSecret;
    }

    /**
     * Verify + handle a raw webhook payload. Returns true if processed, false if
     * ignored (irrelevant event type). Throws on signature failure.
     */
    public boolean handle(String payload, String signatureHeader) throws SignatureVerificationException {
        Event event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);

        switch (event.getType()) {
            case "customer.subscription.created",
                 "customer.subscription.updated" -> {
                applySubscription(event);
                return true;
            }
            case "customer.subscription.deleted" -> {
                cancelSubscription(event);
                return true;
            }
            default -> {
                log.debug("Ignoring Stripe event: {}", event.getType());
                return false;
            }
        }
    }

    private void applySubscription(Event event) {
        event.getDataObjectDeserializer().getObject().ifPresent(obj -> {
            if (!(obj instanceof Subscription sub)) return;

            String tenantId = sub.getMetadata() != null ? sub.getMetadata().get("tenantId") : null;
            // Fall back to looking up by customer id if metadata is absent.
            if (tenantId == null && sub.getCustomer() != null) {
                tenantId = subscriptions.findByStripeCustomer(sub.getCustomer())
                    .map(s -> s.getTenantId()).orElse(null);
            }
            if (tenantId == null) {
                log.warn("Stripe subscription event with no resolvable tenant: {}", sub.getId());
                return;
            }

            String priceId = sub.getItems() != null && !sub.getItems().getData().isEmpty()
                ? sub.getItems().getData().get(0).getPrice().getId()
                : null;
            Plan plan = Plan.fromStripePriceId(priceId);

            Instant periodEnd = sub.getCurrentPeriodEnd() != null
                ? Instant.ofEpochSecond(sub.getCurrentPeriodEnd()) : null;

            subscriptions.applyStripeSubscription(
                tenantId, sub.getCustomer(), sub.getId(), plan,
                mapStatus(sub.getStatus()), periodEnd);
        });
    }

    private void cancelSubscription(Event event) {
        event.getDataObjectDeserializer().getObject().ifPresent(obj -> {
            if (!(obj instanceof Subscription sub)) return;
            subscriptions.findByStripeCustomer(sub.getCustomer()).ifPresent(existing ->
                subscriptions.setPlan(existing.getTenantId(), Plan.FREE, "CANCELED"));
        });
    }

    private String mapStatus(String stripeStatus) {
        if (stripeStatus == null) return "ACTIVE";
        return switch (stripeStatus) {
            case "active", "trialing" -> "ACTIVE";
            case "past_due", "unpaid" -> "PAST_DUE";
            case "canceled", "incomplete_expired" -> "CANCELED";
            default -> stripeStatus.toUpperCase();
        };
    }
}
