package dev.canary.backend.billing;

import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import dev.canary.backend.dto.BillingDtos.BillingStatus;
import dev.canary.backend.dto.BillingDtos.CheckoutResponse;
import dev.canary.backend.dto.BillingDtos.PlanOption;
import dev.canary.backend.exception.BadRequestException;
import dev.canary.backend.persistence.entity.SubscriptionEntity;
import dev.canary.backend.persistence.jpa.IntegrationJpaRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Billing orchestration. Two modes, chosen at runtime by whether a Stripe secret
 * key is configured:
 *
 *   - stripe mode: starting a checkout creates a real Stripe Checkout Session and
 *     returns its URL; Stripe webhooks drive plan changes (see BillingController).
 *   - manual mode (no key): plan changes are applied directly. This keeps the
 *     whole flow demonstrable without a Stripe account — mirrors how the local
 *     profile keeps auth working without real users.
 *
 * Postgres-only.
 *
 * @author Saamarth Attray
 */
@Service
@Profile("postgres")
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final SubscriptionService subscriptions;
    private final ServiceMetaRepository services;
    private final IntegrationJpaRepository integrations;
    private final String publicBaseUrl;
    private final boolean stripeEnabled;

    public BillingService(
        SubscriptionService subscriptions,
        ServiceMetaRepository services,
        IntegrationJpaRepository integrations,
        @Value("${canary.stripe.api-key:}") String stripeApiKey,
        @Value("${canary.public-base-url:http://localhost:8080}") String publicBaseUrl
    ) {
        this.subscriptions = subscriptions;
        this.services = services;
        this.integrations = integrations;
        this.publicBaseUrl = publicBaseUrl;
        this.stripeEnabled = stripeApiKey != null && !stripeApiKey.isBlank();
        if (stripeEnabled) {
            Stripe.apiKey = stripeApiKey;
            log.info("Billing: Stripe mode enabled.");
        } else {
            log.info("Billing: manual mode (no Stripe key configured).");
        }
    }

    public boolean stripeEnabled() {
        return stripeEnabled;
    }

    public BillingStatus status(String tenantId) {
        Plan plan = subscriptions.planFor(tenantId);
        SubscriptionEntity sub = subscriptions.get(tenantId).orElse(null);

        int servicesUsed = services.findAllForTenant(tenantId).size();
        int integrationsUsed = integrations.findByTenantId(tenantId).size();

        List<PlanOption> options = Arrays.stream(Plan.values())
            .map(p -> PlanOption.builder()
                .plan(p.name())
                .name(p.displayName())
                .monthlyPriceCents(p.monthlyPriceCents())
                .maxServices(p.maxServices())
                .maxIntegrations(p.maxIntegrations())
                .historyDays(p.historyDays())
                .current(p == plan)
                .build())
            .collect(Collectors.toList());

        return BillingStatus.builder()
            .plan(plan.name())
            .planName(plan.displayName())
            .status(sub != null ? sub.getStatus() : "ACTIVE")
            .monthlyPriceCents(plan.monthlyPriceCents())
            .currentPeriodEnd(sub != null ? sub.getCurrentPeriodEnd() : null)
            .stripeEnabled(stripeEnabled)
            .servicesUsed(servicesUsed)
            .servicesLimit(plan.maxServices())
            .integrationsUsed(integrationsUsed)
            .integrationsLimit(plan.maxIntegrations())
            .historyDays(plan.historyDays())
            .availablePlans(options)
            .build();
    }

    /**
     * Begin switching to a plan. In Stripe mode this creates a Checkout Session and
     * returns its URL. In manual mode it applies the plan immediately.
     */
    public CheckoutResponse startCheckout(String tenantId, String userEmail, Plan target) {
        if (target == Plan.FREE) {
            // Downgrade to free is immediate in both modes.
            subscriptions.setPlan(tenantId, Plan.FREE, "ACTIVE");
            return CheckoutResponse.builder().mode("manual")
                .message("Switched to the Free plan.").build();
        }

        if (!stripeEnabled) {
            // Manual mode: apply the plan directly so the flow is demonstrable.
            subscriptions.setPlan(tenantId, target, "ACTIVE");
            return CheckoutResponse.builder().mode("manual")
                .message("Plan changed to " + target.displayName()
                    + " (manual mode — no payment was processed).").build();
        }

        // Stripe mode: create a Checkout Session for the target plan's price.
        try {
            SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setSuccessUrl(publicBaseUrl + "/billing?status=success")
                .setCancelUrl(publicBaseUrl + "/billing?status=cancelled")
                .setCustomerEmail(userEmail)
                .putMetadata("tenantId", tenantId)
                .putMetadata("plan", target.name())
                .addLineItem(SessionCreateParams.LineItem.builder()
                    .setPrice(target.stripePriceId())
                    .setQuantity(1L)
                    .build())
                .build();
            Session session = Session.create(params);
            return CheckoutResponse.builder().mode("stripe").checkoutUrl(session.getUrl()).build();
        } catch (StripeException e) {
            log.error("Stripe checkout failed: tenant={} plan={}", tenantId, target, e);
            throw new BadRequestException("Could not start checkout. Please try again.");
        }
    }
}
