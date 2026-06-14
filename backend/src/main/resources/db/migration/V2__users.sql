-- Canary — Layer 2: authentication.
-- Application users, each belonging to a tenant.

CREATE TABLE app_user (
    user_id       VARCHAR(64)  PRIMARY KEY,
    email         VARCHAR(320) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    tenant_id     VARCHAR(64)  NOT NULL,
    display_name  VARCHAR(128),
    role          VARCHAR(16)  NOT NULL DEFAULT 'ADMIN',
    created_at    TIMESTAMPTZ  NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_user_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id)
);

CREATE UNIQUE INDEX idx_user_email ON app_user (email);
