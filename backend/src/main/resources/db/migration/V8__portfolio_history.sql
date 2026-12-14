-- Portfolio history. One row per account per day, copied from broker_account_snapshot by the nightly job.
-- as_of is the London date whose closing prices the values reflect. There is no backfill: history starts
-- with the first snapshot.
CREATE TABLE portfolio_snapshot (
    as_of            DATE           NOT NULL,
    account          VARCHAR(16)    NOT NULL CHECK (account IN ('ISA', 'INVEST')),
    currency         VARCHAR(3)     NOT NULL,
    total_value      NUMERIC(20, 2),
    cash             NUMERIC(20, 2),
    invested_value   NUMERIC(20, 2),
    invested_cost    NUMERIC(20, 2),
    realised_pl      NUMERIC(20, 2),
    unrealised_pl    NUMERIC(20, 2),
    taken_at         TIMESTAMPTZ    NOT NULL,
    PRIMARY KEY (as_of, account)
);

-- Each open position on that day, for per-holding history later.
CREATE TABLE position_snapshot (
    as_of            DATE           NOT NULL,
    account          VARCHAR(16)    NOT NULL CHECK (account IN ('ISA', 'INVEST')),
    broker_ticker    VARCHAR(32)    NOT NULL,
    company_id       BIGINT         REFERENCES company (id) ON DELETE SET NULL,
    quantity         NUMERIC(24, 10) NOT NULL,
    current_price    NUMERIC(24, 10),
    price_currency   VARCHAR(3),
    wallet_currency  VARCHAR(3),
    wallet_value     NUMERIC(20, 2),
    wallet_cost      NUMERIC(20, 2),
    PRIMARY KEY (as_of, account, broker_ticker)
);

-- Trading 212 cash movements: deposits, withdrawals, fees and transfers, in the account currency.
-- amount is as T212 reports it; the sign of a withdrawal is normalised when reading (see BrokerTransaction).
CREATE TABLE broker_transaction (
    id               BIGSERIAL      PRIMARY KEY,
    account          VARCHAR(16)    NOT NULL CHECK (account IN ('ISA', 'INVEST')),
    reference        VARCHAR(128)   NOT NULL,
    type             VARCHAR(32)    NOT NULL,
    amount           NUMERIC(20, 2) NOT NULL,
    currency         VARCHAR(3)     NOT NULL,
    occurred_at      TIMESTAMPTZ    NOT NULL,
    UNIQUE (account, reference)
);
CREATE INDEX broker_transaction_occurred_idx ON broker_transaction (occurred_at);
