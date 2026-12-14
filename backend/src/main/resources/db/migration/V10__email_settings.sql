-- The daily summary email's settings, edited on the Account page. One row only. SMTP itself is
-- configured in .env, not here. last_sent_on stops a second send on the same day (e.g. after a restart).
CREATE TABLE email_settings (
    id               SMALLINT      PRIMARY KEY CHECK (id = 1),
    enabled          BOOLEAN       NOT NULL DEFAULT FALSE,
    recipient        VARCHAR(320),
    send_time        TIME          NOT NULL DEFAULT '07:30',
    last_sent_on     DATE,
    last_attempt_at  TIMESTAMPTZ,
    last_error       TEXT
);

INSERT INTO email_settings (id) VALUES (1);
