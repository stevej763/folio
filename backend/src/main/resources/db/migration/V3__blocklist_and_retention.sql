-- Publishers whose articles are never stored or shown (matched on the publisher name, ignoring case).
CREATE TABLE blocked_publisher (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(255) NOT NULL,
    name_key    VARCHAR(255) NOT NULL UNIQUE,   -- lower(trim(name)), what matching uses
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Low-value auto-generated "stock forecast" sites seen in the first live runs; remove them in the app if wanted.
INSERT INTO blocked_publisher (name, name_key) VALUES
    ('StockInvest.us', 'stockinvest.us'),
    ('Traders Union', 'traders union');

-- Articles older than the retention period are deleted unless kept.
ALTER TABLE article
    ADD COLUMN kept     BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN kept_at  TIMESTAMPTZ;
