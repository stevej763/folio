-- The latest Trading 212 account summary per account: cash, value and profit, in the account's currency.
CREATE TABLE broker_account_snapshot (
    account          VARCHAR(16)    PRIMARY KEY CHECK (account IN ('ISA', 'INVEST')),
    broker_id        BIGINT,                       -- T212's account number
    currency         VARCHAR(3)     NOT NULL,
    total_value      NUMERIC(20, 2),
    cash_available   NUMERIC(20, 2),
    cash_in_pies     NUMERIC(20, 2),
    cash_reserved    NUMERIC(20, 2),
    invested_value   NUMERIC(20, 2),
    invested_cost    NUMERIC(20, 2),
    realised_pl      NUMERIC(20, 2),
    unrealised_pl    NUMERIC(20, 2),
    synced_at        TIMESTAMPTZ    NOT NULL
);
