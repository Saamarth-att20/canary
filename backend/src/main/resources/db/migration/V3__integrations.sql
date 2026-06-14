-- Canary — Layer 3: integration management.
-- One row per (tenant, source) tracking connection status + health.

CREATE TABLE integration (
    tenant_id     VARCHAR(64) NOT NULL,
    source        VARCHAR(32) NOT NULL,
    status        VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ NOT NULL,
    last_event_at TIMESTAMPTZ,
    event_count   BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (tenant_id, source),
    CONSTRAINT fk_integration_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id)
);
