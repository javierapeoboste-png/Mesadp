-- MESA GO PostgreSQL Schema & Initial Migration
-- Multi-tenant SaaS for Restaurants with Real Delivery Zones & Tariffs

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE IF NOT EXISTS users (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  firebase_uid VARCHAR(128) UNIQUE NOT NULL,
  display_name VARCHAR(80) NOT NULL,
  email VARCHAR(120) UNIQUE NOT NULL,
  role VARCHAR(32) NOT NULL DEFAULT 'CUSTOMER',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS subscription_plans (
  id VARCHAR(32) PRIMARY KEY,
  name VARCHAR(40) NOT NULL,
  price_clp INTEGER NOT NULL,
  commission_pct NUMERIC(5,2) NOT NULL,
  max_zones INTEGER NOT NULL,
  max_menu_items INTEGER NOT NULL,
  features_summary TEXT NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO subscription_plans (id, name, price_clp, commission_pct, max_zones, max_menu_items, features_summary)
VALUES
  ('BASIC', 'BÁSICO', 9990, 8.00, 4, 40, 'Tienda digital, mapa real y hasta 4 zonas de delivery'),
  ('PRO', 'PROFESIONAL', 19990, 5.00, 15, 150, 'Hasta 15 zonas, prioridades avanzadas y envío gratis por monto'),
  ('PREMIUM', 'PREMIUM', 29990, 2.50, 50, 500, 'Zonas ilimitadas (50+), menor comisión y soporte prioritario')
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS restaurants (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name VARCHAR(80) NOT NULL,
  category VARCHAR(50) NOT NULL,
  description VARCHAR(400) NOT NULL DEFAULT '',
  phone VARCHAR(30) NOT NULL DEFAULT '',
  address VARCHAR(160) NOT NULL,
  commune VARCHAR(80) NOT NULL,
  subscription_plan_id VARCHAR(32) NOT NULL REFERENCES subscription_plans(id) DEFAULT 'BASIC',
  subscription_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  commission_rate_pct NUMERIC(5,2) NOT NULL DEFAULT 8.00,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS restaurant_locations (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  restaurant_id UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  address VARCHAR(200) NOT NULL,
  commune VARCHAR(80) NOT NULL,
  city VARCHAR(80) NOT NULL DEFAULT 'Santiago',
  lat DOUBLE PRECISION NOT NULL,
  lng DOUBLE PRECISION NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS delivery_zones (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  restaurant_id UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  name VARCHAR(60) NOT NULL,
  color_hex VARCHAR(9) NOT NULL DEFAULT '#6D28D9',
  communes VARCHAR(200) NOT NULL,
  zone_type VARCHAR(16) NOT NULL CHECK (zone_type IN ('POLYGON', 'RADIUS')),
  vertices JSONB NOT NULL DEFAULT '[]'::jsonb,
  center_lat DOUBLE PRECISION NOT NULL,
  center_lng DOUBLE PRECISION NOT NULL,
  radius_meters DOUBLE PRECISION NOT NULL DEFAULT 0,
  estimated_minutes INTEGER NOT NULL DEFAULT 30,
  priority INTEGER NOT NULL DEFAULT 1,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  temporarily_disabled BOOLEAN NOT NULL DEFAULT FALSE,
  schedule_start CHAR(5) NOT NULL DEFAULT '09:00',
  schedule_end CHAR(5) NOT NULL DEFAULT '23:30',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS delivery_zone_prices (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  zone_id UUID NOT NULL REFERENCES delivery_zones(id) ON DELETE CASCADE,
  restaurant_id UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  delivery_price_clp INTEGER NOT NULL CHECK (delivery_price_clp >= 0),
  min_order_clp INTEGER NOT NULL DEFAULT 0 CHECK (min_order_clp >= 0),
  currency CHAR(3) NOT NULL DEFAULT 'CLP',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS delivery_settings (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  restaurant_id UUID UNIQUE NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  free_delivery_threshold_clp INTEGER NOT NULL DEFAULT 25000,
  conflict_resolution_mode VARCHAR(32) NOT NULL DEFAULT 'HIGHEST_PRIORITY',
  coverage_hours_text VARCHAR(60) NOT NULL DEFAULT '09:00 - 23:30',
  delivery_paused BOOLEAN NOT NULL DEFAULT FALSE,
  provider_type VARCHAR(24) NOT NULL DEFAULT 'OPENSTREETMAP',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS delivery_addresses (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  label VARCHAR(50) NOT NULL DEFAULT 'Casa',
  formatted_address VARCHAR(200) NOT NULL,
  commune VARCHAR(80) NOT NULL DEFAULT '',
  lat DOUBLE PRECISION NOT NULL,
  lng DOUBLE PRECISION NOT NULL,
  validated BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS menu_items (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  restaurant_id UUID NOT NULL REFERENCES restaurants(id) ON DELETE CASCADE,
  name VARCHAR(80) NOT NULL,
  description VARCHAR(300) NOT NULL DEFAULT '',
  category VARCHAR(40) NOT NULL DEFAULT 'Principales',
  price_clp INTEGER NOT NULL CHECK (price_clp >= 100),
  available BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS orders (
  id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
  customer_id UUID NOT NULL REFERENCES users(id),
  restaurant_id UUID NOT NULL REFERENCES restaurants(id),
  zone_id UUID NOT NULL REFERENCES delivery_zones(id),
  items JSONB NOT NULL,
  subtotal_clp INTEGER NOT NULL,
  delivery_fee_clp INTEGER NOT NULL,
  total_clp INTEGER NOT NULL,
  commission_clp INTEGER NOT NULL,
  delivery_address VARCHAR(200) NOT NULL,
  delivery_lat DOUBLE PRECISION NOT NULL,
  delivery_lng DOUBLE PRECISION NOT NULL,
  estimated_minutes INTEGER NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_restaurants_owner ON restaurants(owner_id);
CREATE INDEX idx_delivery_zones_rest ON delivery_zones(restaurant_id);
CREATE INDEX idx_delivery_zone_prices_zone ON delivery_zone_prices(zone_id);
CREATE INDEX idx_delivery_addresses_user ON delivery_addresses(user_id);
CREATE INDEX idx_orders_customer ON orders(customer_id);
CREATE INDEX idx_orders_restaurant ON orders(restaurant_id);
