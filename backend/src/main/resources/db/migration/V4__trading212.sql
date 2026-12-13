-- Trading 212 sync. T212 is the source of truth for owned holdings: rows it manages are marked
-- TRADING212, and their shares and cost can't be edited by hand.
ALTER TABLE watchlist_item
    ADD COLUMN source     VARCHAR(16) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'TRADING212')),
    ADD COLUMN synced_at  TIMESTAMPTZ;

-- How each T212 ticker maps to a company. company_id is NULL when no supported listing was found
-- (e.g. a share listed outside London and the US); checked_at says when matching was last tried.
CREATE TABLE broker_instrument (
    broker_ticker  VARCHAR(32)   PRIMARY KEY,
    isin           VARCHAR(12),
    name           VARCHAR(255),
    currency       VARCHAR(3),
    company_id     BIGINT        REFERENCES company (id) ON DELETE SET NULL,
    checked_at     TIMESTAMPTZ   NOT NULL
);

-- Open positions per T212 account, as of the last successful sync. watchlist_item holds the
-- figures combined across accounts.
CREATE TABLE broker_position (
    id                BIGSERIAL     PRIMARY KEY,
    account           VARCHAR(16)   NOT NULL CHECK (account IN ('ISA', 'INVEST')),
    broker_ticker     VARCHAR(32)   NOT NULL,
    company_id        BIGINT        REFERENCES company (id) ON DELETE CASCADE,
    quantity          NUMERIC(24, 10) NOT NULL,
    quantity_in_pies  NUMERIC(24, 10),
    average_price     NUMERIC(24, 10),          -- per share, in price_currency
    current_price     NUMERIC(24, 10),
    price_currency    VARCHAR(3),               -- the instrument's currency as T212 reports it
    wallet_currency   VARCHAR(3),               -- the account's primary currency
    wallet_value      NUMERIC(20, 2),
    wallet_cost       NUMERIC(20, 2),
    wallet_unrealised NUMERIC(20, 2),
    wallet_fx_impact  NUMERIC(20, 2),
    opened_at         TIMESTAMPTZ,
    synced_at         TIMESTAMPTZ   NOT NULL,
    UNIQUE (account, broker_ticker)
);
