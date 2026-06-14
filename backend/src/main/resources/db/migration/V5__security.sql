-- Canary — Layer 5: security polish.
-- Audit trail, refresh tokens, and room for encrypted secrets.

-- Webhook secrets are now stored encrypted (AES-GCM, base64 + version prefix),
-- which is longer than the raw value. Widen the column.
ALTER TABLE tenant_secret ALTER COLUMN secret TYPE VARCHAR(512);

CREATE TABLE audit_log (
    audit_id      VARCHAR(64)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    actor_user_id VARCHAR(64),
    action        VARCHAR(48)  NOT NULL,
    target        VARCHAR(256),
    outcome       VARCHAR(16)  NOT NULL,
    ip_address    VARCHAR(64),
    created_at    TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_audit_tenant_ts ON audit_log (tenant_id, created_at);

CREATE TABLE refresh_token (
    token_id   VARCHAR(64)  PRIMARY KEY,
    token_hash VARCHAR(64)  NOT NULL,
    user_id    VARCHAR(64)  NOT NULL,
    tenant_id  VARCHAR(64)  NOT NULL,
    expires_at TIMESTAMPTZ  NOT NULL,
    revoked    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE UNIQUE INDEX idx_refresh_token_hash ON refresh_token (token_hash);
CREATE INDEX idx_refresh_token_user ON refresh_token (user_id);
