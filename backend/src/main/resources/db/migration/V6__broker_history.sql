-- Trading 212 history: filled orders and dividends. symbol is the app's symbol for the ticker (VOD.L, AAPL)
-- when it maps to a London or US listing, so history lines up with companies whether or not they're
-- still held.
CREATE TABLE broker_order (
    id               BIGSERIAL      PRIMARY KEY,
    account          VARCHAR(16)    NOT NULL CHECK (account IN ('ISA', 'INVEST')),
    order_id         BIGINT         NOT NULL,
    broker_ticker    VARCHAR(32)    NOT NULL,
    symbol           VARCHAR(20),
    name             VARCHAR(255),
    isin             VARCHAR(12),
    side             VARCHAR(4)     NOT NULL CHECK (side IN ('BUY', 'SELL')),
    order_type       VARCHAR(16),
    quantity         NUMERIC(24, 10) NOT NULL,      -- shares filled, always positive
    price            NUMERIC(24, 10),               -- fill price per share, in price_currency
    price_currency   VARCHAR(3),
    filled_at        TIMESTAMPTZ    NOT NULL,
    wallet_currency  VARCHAR(3),                    -- the account currency
    net_value        NUMERIC(20, 2),                -- what it cost or raised, in wallet_currency
    realised_pl      NUMERIC(20, 2),
    fees             NUMERIC(20, 2),                -- stamp duty, FX and other charges
    fx_rate          NUMERIC(24, 10),
    UNIQUE (account, order_id)
);
CREATE INDEX broker_order_symbol_idx ON broker_order (symbol, filled_at DESC);
CREATE INDEX broker_order_filled_idx ON broker_order (filled_at DESC);

CREATE TABLE broker_dividend (
    id                  BIGSERIAL      PRIMARY KEY,
    account             VARCHAR(16)    NOT NULL CHECK (account IN ('ISA', 'INVEST')),
    reference           VARCHAR(128)   NOT NULL,
    broker_ticker       VARCHAR(32)    NOT NULL,
    symbol              VARCHAR(20),
    name                VARCHAR(255),
    amount              NUMERIC(20, 2) NOT NULL,     -- received, in currency (the account currency)
    currency            VARCHAR(3)     NOT NULL,
    gross_per_share     NUMERIC(24, 10),             -- in ticker_currency
    ticker_currency     VARCHAR(3),
    quantity            NUMERIC(24, 10),
    paid_on             TIMESTAMPTZ    NOT NULL,
    dividend_type       VARCHAR(48),
    UNIQUE (account, reference)
);
CREATE INDEX broker_dividend_symbol_idx ON broker_dividend (symbol, paid_on DESC);
CREATE INDEX broker_dividend_paid_idx ON broker_dividend (paid_on DESC);
