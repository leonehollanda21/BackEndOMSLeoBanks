-- Migration V1: Criação da tabela de ordens (orders)
-- OMS — LeoBanks
-- Usa UUID nativo do PostgreSQL e ENUM-like via CHECK CONSTRAINT

CREATE TABLE IF NOT EXISTS orders (
    id            UUID        NOT NULL DEFAULT gen_random_uuid(),
    account_id    UUID        NOT NULL,
    asset_id      VARCHAR(20) NOT NULL,
    quantity      NUMERIC(18, 8) NOT NULL CHECK (quantity > 0),
    unit_price    NUMERIC(18, 8) NOT NULL CHECK (unit_price > 0),
    total_amount  NUMERIC(18, 8) GENERATED ALWAYS AS (quantity * unit_price) STORED,
    order_type    VARCHAR(10) NOT NULL CHECK (order_type IN ('BUY', 'SELL')),
    status        VARCHAR(30) NOT NULL DEFAULT 'PENDING_FUNDS'
                  CHECK (status IN ('PENDING_FUNDS', 'CONFIRMED', 'REJECTED', 'EXECUTED', 'CANCELLED')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_orders PRIMARY KEY (id)
);

-- Índices de alta performance para consultas frequentes
CREATE INDEX IF NOT EXISTS idx_orders_account_id  ON orders (account_id);
CREATE INDEX IF NOT EXISTS idx_orders_status       ON orders (status);
CREATE INDEX IF NOT EXISTS idx_orders_asset_id     ON orders (asset_id);
CREATE INDEX IF NOT EXISTS idx_orders_created_at   ON orders (created_at DESC);

-- Tabela de catálogo de ativos financeiros
CREATE TABLE IF NOT EXISTS assets (
    id            VARCHAR(20) NOT NULL,
    name          VARCHAR(100) NOT NULL,
    asset_type    VARCHAR(20) NOT NULL CHECK (asset_type IN ('STOCK', 'FII', 'BDR', 'ETF', 'FIXED_INCOME')),
    is_active     BOOLEAN     NOT NULL DEFAULT true,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_assets PRIMARY KEY (id)
);

-- Seed de ativos iniciais para testes
INSERT INTO assets (id, name, asset_type) VALUES
    ('PETR4',  'Petrobras PN',           'STOCK'),
    ('VALE3',  'Vale ON',                 'STOCK'),
    ('ITUB4',  'Itaú Unibanco PN',        'STOCK'),
    ('MXRF11', 'Maxi Renda FII',          'FII'),
    ('BOVA11', 'iShares Ibovespa ETF',    'ETF')
ON CONFLICT (id) DO NOTHING;
