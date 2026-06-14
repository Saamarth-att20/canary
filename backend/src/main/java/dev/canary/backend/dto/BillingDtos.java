package dev.canary.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Billing DTOs for the Settings → Billing page.
 *
 * @author Saamarth Attray
 */
public final class BillingDtos {

    private BillingDtos() {}

    /** Current subscription + usage against limits. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BillingStatus {
        private String plan;              // FREE / PRO / ENTERPRISE
        private String planName;          // display name
        private String status;            // ACTIVE / PAST_DUE / ...
        private int monthlyPriceCents;
        private Instant currentPeriodEnd;
        private boolean stripeEnabled;    // is Stripe configured server-side?

        private int servicesUsed;
        private int servicesLimit;        // -1 = unlimited
        private int integrationsUsed;
        private int integrationsLimit;    // -1 = unlimited
        private int historyDays;

        private List<PlanOption> availablePlans;
    }

    /** A plan the tenant could switch to, for the pricing UI. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlanOption {
        private String plan;
        private String name;
        private int monthlyPriceCents;
        private int maxServices;
        private int maxIntegrations;
        private int historyDays;
        private boolean current;
    }

    /** Response when starting a checkout — either a Stripe URL or a manual confirmation. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckoutResponse {
        private String mode;          // "stripe" | "manual"
        private String checkoutUrl;   // present in stripe mode
        private String message;       // present in manual mode
    }
}
