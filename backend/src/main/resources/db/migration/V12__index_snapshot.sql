-- Market index closes (FTSE 100, FTSE 250, S&P 500, ...) saved with the nightly portfolio snapshot, so the
-- daily email can say whether the portfolio beat them. market_date is the London date of the quote: when it
-- isn't as_of, that market didn't trade that day (a US holiday, say).
CREATE TABLE index_snapshot (
    as_of           DATE           NOT NULL,
    symbol          VARCHAR(32)    NOT NULL,
    label           TEXT           NOT NULL,
    close           NUMERIC(19, 6) NOT NULL,
    previous_close  NUMERIC(19, 6),
    change_percent  NUMERIC(12, 6),
    currency        VARCHAR(8),
    market_date     DATE,
    taken_at        TIMESTAMPTZ    NOT NULL,
    PRIMARY KEY (as_of, symbol)
);
