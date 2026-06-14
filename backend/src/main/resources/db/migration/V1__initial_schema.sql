-- Canary — initial schema (Layer 1: persistence + tenant isolation)
-- Every data table carries tenant_id and is indexed by it.

CREATE TABLE tenant (
    tenant_id   VARCHAR(64)  PRIMARY KEY,
    name        VARCHAR(255) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE service (
    tenant_id   VARCHAR(64)  NOT NULL,
    service_id  VARCHAR(64)  NOT NULL,
    name        VARCHAR(255) NOT NULL,
    team        VARCHAR(128),
    description VARCHAR(512),
    PRIMARY KEY (tenant_id, service_id),
    CONSTRAINT fk_service_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id)
);

CREATE TABLE signal (
    signal_id   VARCHAR(64)  PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    service_id  VARCHAR(64),
    source      VARCHAR(32)  NOT NULL,
    type        VARCHAR(48)  NOT NULL,
    actor       VARCHAR(256),
    target      VARCHAR(256),
    timestamp   TIMESTAMPTZ  NOT NULL,
    metadata    JSONB
);
CREATE INDEX idx_signal_tenant_service_ts ON signal (tenant_id, service_id, timestamp);
CREATE INDEX idx_signal_tenant_ts         ON signal (tenant_id, timestamp);

CREATE TABLE risk_score (
    id            VARCHAR(80)  PRIMARY KEY,
    tenant_id     VARCHAR(64)  NOT NULL,
    service_id    VARCHAR(64)  NOT NULL,
    computed_at   TIMESTAMPTZ  NOT NULL,
    overall_score INTEGER      NOT NULL,
    factors       JSONB        NOT NULL
);
CREATE INDEX idx_score_tenant_service_ts ON risk_score (tenant_id, service_id, computed_at);

CREATE TABLE alert (
    alert_id     VARCHAR(64)  PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL,
    service_id   VARCHAR(64)  NOT NULL,
    service_name VARCHAR(256),
    severity     VARCHAR(16)  NOT NULL,
    score        INTEGER      NOT NULL,
    triggered_at TIMESTAMPTZ  NOT NULL,
    resolved     BOOLEAN      NOT NULL DEFAULT FALSE,
    resolved_at  TIMESTAMPTZ,
    summary      VARCHAR(512),
    explanation  TEXT,
    factor_ids   JSONB
);
CREATE INDEX idx_alert_tenant_resolved  ON alert (tenant_id, resolved);
CREATE INDEX idx_alert_tenant_triggered ON alert (tenant_id, triggered_at);
CREATE INDEX idx_alert_service          ON alert (tenant_id, service_id, resolved);

CREATE TABLE service_mapping (
    tenant_id   VARCHAR(64)  NOT NULL,
    source      VARCHAR(32)  NOT NULL,
    external_id VARCHAR(256) NOT NULL,
    service_id  VARCHAR(64)  NOT NULL,
    PRIMARY KEY (tenant_id, source, external_id)
);

CREATE TABLE tenant_secret (
    tenant_id VARCHAR(64)  NOT NULL,
    source    VARCHAR(32)  NOT NULL,
    secret    VARCHAR(256) NOT NULL,
    PRIMARY KEY (tenant_id, source)
);
