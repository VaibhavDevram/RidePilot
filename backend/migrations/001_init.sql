-- RidePilot PostgreSQL Database Migration (001_init.sql)
-- Compatible with PostgreSQL 13+ (gen_random_uuid() is built-in) and PGlite persistent local storage.

CREATE TABLE IF NOT EXISTS drivers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_number TEXT UNIQUE NOT NULL,
    linked_gmail TEXT UNIQUE,
    full_name TEXT NOT NULL DEFAULT '',
    state_name TEXT NOT NULL DEFAULT '',
    city_name TEXT NOT NULL DEFAULT '',
    working_categories TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    preferred_language TEXT NOT NULL DEFAULT 'en' CHECK (preferred_language IN ('en', 'hi', 'mr')),
    subscription_tier TEXT NOT NULL DEFAULT 'NONE' CHECK (subscription_tier IN ('NONE', 'PASS_24H', 'WEEKLY', 'MONTHLY')),
    subscription_valid_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS otp_challenges (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    target TEXT NOT NULL,
    channel TEXT NOT NULL CHECK (channel IN ('PHONE', 'EMAIL')),
    purpose TEXT NOT NULL CHECK (purpose IN ('LOGIN', 'CHANGE_OLD', 'CHANGE_NEW')),
    code_hash TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_otp_challenges_lookup
    ON otp_challenges (target, channel, purpose, created_at DESC);

CREATE TABLE IF NOT EXISTS subscription_plans (
    tier TEXT PRIMARY KEY CHECK (tier IN ('PASS_24H', 'WEEKLY', 'MONTHLY')),
    title TEXT NOT NULL,
    duration_hours INTEGER NOT NULL,
    price_rupees INTEGER NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO subscription_plans (tier, title, duration_hours, price_rupees, active)
VALUES
    ('PASS_24H', '24 Hours Pass', 24, 29, TRUE),
    ('WEEKLY', 'Weekly Pass (7 Days)', 168, 99, TRUE),
    ('MONTHLY', 'Monthly Pass (30 Days)', 720, 299, TRUE)
ON CONFLICT (tier) DO UPDATE SET
    title = EXCLUDED.title,
    duration_hours = EXCLUDED.duration_hours,
    price_rupees = EXCLUDED.price_rupees,
    active = EXCLUDED.active;

CREATE TABLE IF NOT EXISTS payment_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    order_id TEXT UNIQUE NOT NULL,
    tier TEXT NOT NULL REFERENCES subscription_plans(tier),
    amount_rupees INTEGER NOT NULL,
    upi_app_package TEXT NOT NULL DEFAULT '',
    gateway_provider TEXT NOT NULL DEFAULT 'UPI_INTENT',
    gateway_order_id TEXT,
    gateway_reference_id TEXT,
    status TEXT NOT NULL CHECK (status IN ('INITIATED', 'PENDING', 'VERIFIED', 'FAILED')),
    webhook_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE payment_transactions ADD COLUMN IF NOT EXISTS gateway_order_id TEXT;

CREATE INDEX IF NOT EXISTS idx_payments_driver
    ON payment_transactions (driver_id, created_at DESC);

CREATE TABLE IF NOT EXISTS rides (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    local_id BIGINT NOT NULL,
    platform TEXT NOT NULL,
    service_category TEXT NOT NULL,
    fare_rupees NUMERIC(10, 2) NOT NULL,
    distance_km NUMERIC(8, 2) NOT NULL,
    pickup_distance_km NUMERIC(8, 2) NOT NULL DEFAULT 0,
    duration_minutes INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL,
    pickup_area TEXT NOT NULL DEFAULT '',
    drop_area TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    source TEXT NOT NULL,
    verified_capture BOOLEAN NOT NULL DEFAULT TRUE,
    occurred_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (driver_id, local_id, occurred_at)
);

CREATE INDEX IF NOT EXISTS idx_rides_driver
    ON rides (driver_id, occurred_at DESC);
