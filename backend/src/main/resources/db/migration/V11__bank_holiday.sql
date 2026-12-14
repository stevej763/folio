-- UK (England and Wales) bank holidays, synced from GOV.UK. The London Stock Exchange is shut on these
-- days, so the daily email isn't sent on them and the day's change skips over them.
CREATE TABLE bank_holiday (
    day        DATE         PRIMARY KEY,
    title      TEXT         NOT NULL,
    synced_at  TIMESTAMPTZ  NOT NULL
);
