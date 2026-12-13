-- Listed companies the user owns or watches.
-- symbol uses Yahoo-style notation: VOD.L (London), AAPL / BRK-B (US).
CREATE TABLE company (
    id                      BIGSERIAL PRIMARY KEY,
    symbol                  VARCHAR(20)  NOT NULL UNIQUE,
    base_symbol             VARCHAR(16)  NOT NULL,
    market                  VARCHAR(8)   NOT NULL CHECK (market IN ('UK', 'US')),
    exchange_mic            VARCHAR(8),               -- ISO 10383, e.g. XLON, XNAS, XNYS
    exchange_name           VARCHAR(64),
    country                 VARCHAR(2)   NOT NULL,    -- ISO 3166 of the listing market
    currency                VARCHAR(3)   NOT NULL,    -- quote currency: GBX (pence), GBP, USD
    name                    VARCHAR(255) NOT NULL,
    lei                     VARCHAR(20),                -- Legal Entity Identifier (FCA NSM lookups)
    companies_house_number  VARCHAR(8),               -- UK registered companies
    cik                     VARCHAR(10),                -- SEC registrants
    industry                VARCHAR(128),
    logo_url                TEXT,
    aliases                 TEXT[]       NOT NULL DEFAULT '{}',
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE watchlist_item (
    id                   BIGSERIAL PRIMARY KEY,
    company_id           BIGINT       NOT NULL UNIQUE REFERENCES company (id) ON DELETE CASCADE,
    status               VARCHAR(16)  NOT NULL CHECK (status IN ('OWNED', 'WATCHING')),
    shares               NUMERIC(20, 6),
    cost_basis           NUMERIC(20, 6),              -- average price paid per share
    cost_basis_currency  VARCHAR(3),                  -- GBX, GBP, USD, ...
    notes                TEXT,
    added_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (cost_basis IS NULL OR cost_basis_currency IS NOT NULL)
);

CREATE TABLE article (
    id               BIGSERIAL PRIMARY KEY,
    provider         VARCHAR(32)  NOT NULL,
    provider_id      VARCHAR(255),
    url              TEXT         NOT NULL,
    url_hash         VARCHAR(64)  NOT NULL UNIQUE,  -- sha256 of canonical URL
    title            TEXT         NOT NULL,
    title_norm_hash  VARCHAR(64)  NOT NULL,         -- sha256 of normalized title, for syndication dedup
    summary          TEXT,
    publisher        VARCHAR(255),
    image_url        TEXT,
    published_at     TIMESTAMPTZ  NOT NULL,
    fetched_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    raw              JSONB,
    search_vector    TSVECTOR GENERATED ALWAYS AS (
        setweight(to_tsvector('english', coalesce(title, '')), 'A') ||
        setweight(to_tsvector('english', coalesce(summary, '')), 'B')
    ) STORED
);

CREATE INDEX article_published_at_idx ON article (published_at DESC);
CREATE INDEX article_title_norm_idx   ON article (title_norm_hash, published_at);
CREATE INDEX article_search_idx       ON article USING GIN (search_vector);

CREATE TABLE article_company (
    article_id          BIGINT       NOT NULL REFERENCES article (id) ON DELETE CASCADE,
    company_id          BIGINT       NOT NULL REFERENCES company (id) ON DELETE CASCADE,
    match_type          VARCHAR(16)  NOT NULL CHECK (match_type IN ('PROVIDER_TAG', 'KEYWORD')),
    relevance           REAL         NOT NULL,
    provider_sentiment  REAL,
    PRIMARY KEY (article_id, company_id)
);

CREATE INDEX article_company_company_idx ON article_company (company_id, article_id);

-- Regulatory announcements and registry filings: RNS via the FCA NSM, Companies House, SEC EDGAR.
CREATE TABLE filing (
    id           BIGSERIAL PRIMARY KEY,
    company_id   BIGINT       NOT NULL REFERENCES company (id) ON DELETE CASCADE,
    source       VARCHAR(24)  NOT NULL CHECK (source IN ('FCA_NSM', 'COMPANIES_HOUSE', 'SEC')),
    external_id  VARCHAR(128) NOT NULL,
    type         VARCHAR(128) NOT NULL,   -- e.g. "Trading Statement", "8-K", "AA" (accounts)
    category     VARCHAR(64),             -- e.g. "Financial Results", "Holdings"
    title        TEXT         NOT NULL,
    url          TEXT         NOT NULL,
    filed_at     TIMESTAMPTZ  NOT NULL,
    noisy        BOOLEAN      NOT NULL DEFAULT FALSE,  -- routine items hidden from the ticker
    UNIQUE (source, external_id)
);

CREATE INDEX filing_company_filed_idx ON filing (company_id, filed_at DESC);
CREATE INDEX filing_filed_idx         ON filing (filed_at DESC) WHERE NOT noisy;

-- Polling state per provider, and per company for providers that are queried company by company.
CREATE TABLE provider_cursor (
    id               BIGSERIAL PRIMARY KEY,
    provider         VARCHAR(32)  NOT NULL,
    company_id       BIGINT       REFERENCES company (id) ON DELETE CASCADE,
    last_fetched_at  TIMESTAMPTZ,
    last_success_at  TIMESTAMPTZ,
    last_error       TEXT,
    UNIQUE NULLS NOT DISTINCT (provider, company_id)
);
