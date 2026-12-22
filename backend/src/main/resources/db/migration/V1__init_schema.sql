-- Prowider Lead Generation & Automatic Distribution System Schema

CREATE TABLE IF NOT EXISTS services (
    id              BIGSERIAL PRIMARY KEY,
    code            VARCHAR(32)  NOT NULL UNIQUE,
    name            VARCHAR(100) NOT NULL,
    rotation_index  BIGINT       NOT NULL DEFAULT 0 CHECK (rotation_index >= 0)
);

CREATE TABLE IF NOT EXISTS providers (
    id                   BIGSERIAL PRIMARY KEY,
    name                 VARCHAR(100) NOT NULL UNIQUE,
    email                VARCHAR(160) NOT NULL,
    monthly_quota        INT          NOT NULL DEFAULT 10,
    leads_received       INT          NOT NULL DEFAULT 0,
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    subscription_status  VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    version              BIGINT       NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_providers_subscription_status
        CHECK (subscription_status IN ('ACTIVE', 'EXPIRED', 'PENDING')),
    CONSTRAINT chk_providers_quota_bounds
        CHECK (monthly_quota > 0 AND leads_received >= 0 AND leads_received <= monthly_quota)
);

CREATE TABLE IF NOT EXISTS provider_services (
    provider_id  BIGINT NOT NULL REFERENCES providers(id) ON DELETE CASCADE,
    service_id   BIGINT NOT NULL REFERENCES services(id) ON DELETE CASCADE,
    PRIMARY KEY (provider_id, service_id)
);

CREATE TABLE IF NOT EXISTS leads (
    id                 BIGSERIAL PRIMARY KEY,
    customer_name      VARCHAR(120) NOT NULL,
    mobile_number      VARCHAR(20)  NOT NULL,
    city               VARCHAR(100) NOT NULL,
    service_id         BIGINT       NOT NULL REFERENCES services(id),
    description        TEXT         NOT NULL,
    allocation_status  VARCHAR(30)  NOT NULL,
    pending_reason     TEXT,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_leads_mobile_service UNIQUE (mobile_number, service_id),
    CONSTRAINT chk_leads_allocation_status
        CHECK (allocation_status IN ('ALLOCATED', 'PENDING_ALLOCATION'))
);

CREATE TABLE IF NOT EXISTS lead_assignments (
    id                   BIGSERIAL PRIMARY KEY,
    lead_id              BIGINT      NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
    provider_id          BIGINT      NOT NULL REFERENCES providers(id),
    is_mandatory         BOOLEAN     NOT NULL DEFAULT FALSE,
    notification_status  VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    notification_error   TEXT,
    retry_count          INT         NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    assigned_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_lead_assignments_lead_provider UNIQUE (lead_id, provider_id),
    CONSTRAINT chk_lead_assignments_notification_status
        CHECK (notification_status IN ('SENT', 'FAILED', 'PENDING'))
);

CREATE TABLE IF NOT EXISTS payments (
    id                 BIGSERIAL PRIMARY KEY,
    provider_id        BIGINT         NOT NULL REFERENCES providers(id),
    amount             NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    status             VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    external_order_id  VARCHAR(100)   NOT NULL UNIQUE,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payments_status
        CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED'))
);

CREATE TABLE IF NOT EXISTS payment_webhook_events (
    id               BIGSERIAL PRIMARY KEY,
    event_id         VARCHAR(160) NOT NULL UNIQUE,
    payment_id       BIGINT       REFERENCES payments(id),
    event_type       VARCHAR(64)  NOT NULL,
    signature_valid  BOOLEAN      NOT NULL,
    status           VARCHAR(30)  NOT NULL,
    payload          TEXT         NOT NULL,
    processed_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_webhook_events_status
        CHECK (status IN ('PROCESSED', 'REJECTED_SIGNATURE', 'DUPLICATE', 'FAILED'))
);

-- Indexes for fast dashboard queries, filtering, and webhook audit lookups
CREATE INDEX IF NOT EXISTS idx_provider_services_service_id ON provider_services(service_id);
CREATE INDEX IF NOT EXISTS idx_leads_service_id ON leads(service_id);
CREATE INDEX IF NOT EXISTS idx_leads_allocation_status ON leads(allocation_status);
CREATE INDEX IF NOT EXISTS idx_leads_created_at ON leads(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_lead_assignments_provider_id ON lead_assignments(provider_id);
CREATE INDEX IF NOT EXISTS idx_lead_assignments_notification_status ON lead_assignments(notification_status);
CREATE INDEX IF NOT EXISTS idx_payments_provider_id ON payments(provider_id);
CREATE INDEX IF NOT EXISTS idx_webhook_events_processed_at ON payment_webhook_events(processed_at DESC);
