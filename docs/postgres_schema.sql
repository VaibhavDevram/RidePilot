-- RidePilot PostgreSQL Schema (Production Backend)
-- Compatible with PostgreSQL 15+ (NestJS + Prisma / self-hosted / RDS / Supabase)

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE IF NOT EXISTS drivers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_number TEXT UNIQUE NOT NULL,
    linked_gmail TEXT UNIQUE NOT NULL,
    display_name TEXT NOT NULL DEFAULT '',
    city TEXT NOT NULL DEFAULT 'Pune',
    working_categories TEXT[] NOT NULL DEFAULT ARRAY['AUTO'],
    preferred_language TEXT NOT NULL DEFAULT 'en' CHECK (preferred_language IN ('en', 'hi', 'mr')),
    subscription_tier TEXT NOT NULL DEFAULT 'FREE_TRIAL' CHECK (subscription_tier IN ('FREE_TRIAL', 'PRO_MONTHLY', 'PRO_YEARLY')),
    subscription_valid_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS filter_rules (
    driver_id UUID PRIMARY KEY REFERENCES drivers(id) ON DELETE CASCADE,
    profile_name TEXT NOT NULL DEFAULT 'NORMAL_WORKING',
    min_fare_rupees NUMERIC(10, 2) NOT NULL DEFAULT 40.00,
    min_rupees_per_km NUMERIC(10, 2) NOT NULL DEFAULT 12.00,
    max_pickup_distance_km NUMERIC(6, 2) NOT NULL DEFAULT 3.50,
    max_trip_distance_km NUMERIC(6, 2) NOT NULL DEFAULT 25.00,
    enabled_platforms TEXT[] NOT NULL DEFAULT ARRAY['OLA','UBER','RAPIDO','ZOMATO','SWIGGY','ZEPTO','BLINKIT'],
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS rides (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    local_id BIGINT NOT NULL,
    platform TEXT NOT NULL CHECK (platform IN (
        'UBER', 'OLA', 'RAPIDO', 'ZOMATO', 'SWIGGY', 'ZEPTO', 'BLINKIT', 'INSTAMART', 'FLIPKART_MINUTES', 'PORTER', 'OTHER'
    )),
    service_category TEXT NOT NULL CHECK (service_category IN (
        'CAB', 'AUTO', 'BIKE_TAXI', 'FOOD_DELIVERY', 'QUICK_COMMERCE', 'PARCEL'
    )),
    fare_rupees NUMERIC(10, 2) NOT NULL CHECK (fare_rupees >= 0),
    distance_km NUMERIC(8, 2) NOT NULL CHECK (distance_km >= 0),
    pickup_distance_km NUMERIC(8, 2) NOT NULL DEFAULT 0.00,
    duration_minutes INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL CHECK (status IN (
        'ACCEPTED', 'COMPLETED', 'CANCELLED', 'REJECTED_BY_FILTER', 'EXPIRED', 'UNKNOWN'
    )),
    pickup_area TEXT NOT NULL DEFAULT '',
    drop_area TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    source TEXT NOT NULL CHECK (source IN ('NOTIFICATION', 'ACCESSIBILITY', 'SIMULATOR')),
    verified_capture BOOLEAN NOT NULL DEFAULT TRUE,
    occurred_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (driver_id, local_id, occurred_at)
);

CREATE INDEX IF NOT EXISTS idx_rides_driver_occurred
    ON rides (driver_id, occurred_at DESC);

CREATE TABLE IF NOT EXISTS payment_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    gateway_provider TEXT NOT NULL,
    gateway_order_id TEXT UNIQUE NOT NULL,
    subscription_tier TEXT NOT NULL,
    amount_rupees NUMERIC(10, 2) NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('INITIATED', 'PENDING', 'VERIFIED', 'FAILED')),
    webhook_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS shift_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_id UUID NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
