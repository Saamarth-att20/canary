-- =============================================================================
-- V6__agent_api_keys.sql
-- Agent infrastructure layer: API keys with scope/rate-tier, immutable audit log.
-- =============================================================================

CREATE TABLE agent_api_keys (
    id              BIGSERIAL       PRIMARY KEY,
    tenant_id       VARCHAR(64)     NOT NULL,
    label           VARCHAR(128)    NOT NULL,
    key_hash        VARCHAR(72)     NOT NULL,
    key_prefix      VARCHAR(16)     NOT NULL,
    scope           VARCHAR(16)     NOT NULL DEFAULT 'READ',
    rate_tier       VARCHAR(16)     NOT NULL DEFAULT 'STANDARD',
    revoked         BOOLEAN         NOT NULL DEFAULT FALSE,
    revoked_at      TIMESTAMPTZ,
    revoked_reason  VARCHAR(256),
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    last_used_at    TIMESTAMPTZ,
    CONSTRAINT agent_api_keys_scope_check     CHECK (scope     IN ('READ','READ_WRITE','ACT')),
    CONSTRAINT agent_api_keys_rate_tier_check CHECK (rate_tier IN ('STANDARD','ELEVATED','UNLIMITED'))
);

CREATE INDEX idx_agent_api_keys_tenant        ON agent_api_keys (tenant_id);
CREATE INDEX idx_agent_api_keys_tenant_prefix ON agent_api_keys (tenant_id, key_prefix);
CREATE INDEX idx_agent_api_keys_active        ON agent_api_keys (tenant_id, revoked) WHERE revoked = FALSE;

CREATE TABLE agent_action_audit (
    id              BIGSERIAL       PRIMARY KEY,
    tenant_id       VARCHAR(64)     NOT NULL,
    api_key_id      BIGINT          REFERENCES agent_api_keys(id) ON DELETE SET NULL,
    key_prefix      VARCHAR(16),
    action_type     VARCHAR(64)     NOT NULL,
    service_id      VARCHAR(64),
    request_payload JSONB           NOT NULL DEFAULT '{}',
    outcome         VARCHAR(32)     NOT NULL,
    failure_reason  VARCHAR(512),
    executed_at     TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    CONSTRAINT agent_action_audit_outcome_check CHECK (outcome IN ('SUCCESS','FAILED','REJECTED_SCOPE','REJECTED_RATE_LIMIT'))
);

CREATE INDEX idx_agent_action_audit_tenant      ON agent_action_audit (tenant_id);
CREATE INDEX idx_agent_action_audit_tenant_time ON agent_action_audit (tenant_id, executed_at DESC);
CREATE INDEX idx_agent_action_audit_key         ON agent_action_audit (tenant_id, api_key_id, executed_at DESC);
CREATE INDEX idx_agent_action_audit_service     ON agent_action_audit (tenant_id, service_id, executed_at DESC);

COMMENT ON TABLE  agent_api_keys             IS 'API keys for agent callers. BCrypt hash only — raw key never stored.';
COMMENT ON TABLE  agent_action_audit         IS 'Immutable audit log for /v1/act. Never UPDATE or DELETE rows.';
