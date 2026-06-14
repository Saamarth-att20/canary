package dev.canary.backend.billing;

/**
 * Subscription plans and the limits each enforces.
 *
 * Limits are checked at the point of action (connecting an integration, adding a
 * service) by {@link PlanLimitService}. A value of -1 means unlimited.
 *
 * The price ids map to Stripe Price objects; they're only used when Stripe billing
 * is enabled. In manual mode they're ignored.
 *
 * @author Saamarth Attray
 */
public enum Plan {

    FREE(
        "Free",
        0,                       // monthly price (USD cents)
        3,                       // max services
        1,                       // max integrations
        7,                       // history retention (days)
        null                     // stripe price id
    ),
    PRO(
        "Pro",
        9900,                    // $99 / month
        50,
        4,
        90,
        "price_pro_monthly"      // replace with your real Stripe price id
    ),
    ENTERPRISE(
        "Enterprise",
        49900,                   // $499 / month
        -1,                      // unlimited services
        -1,                      // unlimited integrations
        365,
        "price_enterprise_monthly"
    );

    private final String displayName;
    private final int monthlyPriceCents;
    private final int maxServices;
    private final int maxIntegrations;
    private final int historyDays;
    private final String stripePriceId;

    Plan(String displayName, int monthlyPriceCents, int maxServices,
         int maxIntegrations, int historyDays, String stripePriceId) {
        this.displayName = displayName;
        this.monthlyPriceCents = monthlyPriceCents;
        this.maxServices = maxServices;
        this.maxIntegrations = maxIntegrations;
        this.historyDays = historyDays;
        this.stripePriceId = stripePriceId;
    }

    public String displayName()     { return displayName; }
    public int monthlyPriceCents()  { return monthlyPriceCents; }
    public int maxServices()        { return maxServices; }
    public int maxIntegrations()    { return maxIntegrations; }
    public int historyDays()        { return historyDays; }
    public String stripePriceId()   { return stripePriceId; }

    public boolean isUnlimited(int limit) { return limit < 0; }

    /** Resolve a plan from its Stripe price id (used when handling Stripe webhooks). */
    public static Plan fromStripePriceId(String priceId) {
        for (Plan p : values()) {
            if (priceId != null && priceId.equals(p.stripePriceId)) return p;
        }
        return FREE;
    }
}
