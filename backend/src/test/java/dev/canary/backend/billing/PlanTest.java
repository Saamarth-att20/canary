package dev.canary.backend.billing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link Plan} limits and Stripe price-id resolution.
 *
 * @author Saamarth Attray
 */
class PlanTest {

    @Test
    void freePlan_hasTightLimits() {
        assertThat(Plan.FREE.maxServices()).isEqualTo(3);
        assertThat(Plan.FREE.maxIntegrations()).isEqualTo(1);
        assertThat(Plan.FREE.monthlyPriceCents()).isZero();
    }

    @Test
    void enterprise_isUnlimited() {
        assertThat(Plan.ENTERPRISE.isUnlimited(Plan.ENTERPRISE.maxServices())).isTrue();
        assertThat(Plan.ENTERPRISE.isUnlimited(Plan.ENTERPRISE.maxIntegrations())).isTrue();
    }

    @Test
    void proPlan_isMidTier() {
        assertThat(Plan.PRO.maxIntegrations()).isEqualTo(4);
        assertThat(Plan.PRO.monthlyPriceCents()).isEqualTo(9900);
        assertThat(Plan.PRO.isUnlimited(Plan.PRO.maxServices())).isFalse();
    }

    @Test
    void resolvesPlanFromStripePriceId() {
        assertThat(Plan.fromStripePriceId("price_pro_monthly")).isEqualTo(Plan.PRO);
        assertThat(Plan.fromStripePriceId("price_enterprise_monthly")).isEqualTo(Plan.ENTERPRISE);
        assertThat(Plan.fromStripePriceId("unknown")).isEqualTo(Plan.FREE);
        assertThat(Plan.fromStripePriceId(null)).isEqualTo(Plan.FREE);
    }
}
