-- The weekly, monthly and end-of-year round-up emails. Each has its own on/off switch and send record; they
-- share the daily email's recipient and send time (email_settings). last_sent_on stops a second send of the
-- same round-up on the same day.
CREATE TABLE email_roundup (
    kind             VARCHAR(16)   PRIMARY KEY CHECK (kind IN ('WEEKLY', 'MONTHLY', 'YEARLY')),
    enabled          BOOLEAN       NOT NULL DEFAULT FALSE,
    last_sent_on     DATE,
    last_attempt_at  TIMESTAMPTZ,
    last_error       TEXT
);

INSERT INTO email_roundup (kind) VALUES ('WEEKLY'), ('MONTHLY'), ('YEARLY');
