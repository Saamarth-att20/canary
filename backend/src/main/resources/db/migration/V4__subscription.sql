-- Canary — Layer 4: billing. One subscription per tenant.

CREATE TABLE subscription (
    tenant_id              VARCHAR(64) PRIMARY KEY,
    plan                   VARCHAR(16) NOT NULL DEFAULT 'FREE',
    status                 VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    stripe_customer_id     VARCHAR(64),
    stripe_subscription_id VARCHAR(64),
    current_period_end     TIMESTAMPTZ,
    updated_at             TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_subscription_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id)
);

CREATE INDEX idx_subscription_stripe_customer ON subscription (stripe_customer_id);
CREATE INDEX idx_subscription_stripe_sub ON subscription (stripe_subscription_id);
