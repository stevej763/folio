-- Companies the user owns or watches (and any company referenced by ingested news).
CREATE TABLE company (
    id          BIGSERIAL PRIMARY KEY,
    ticker      VARCHAR(16)  NOT NULL UNIQUE,
    name        VARCHAR(255) NOT NULL,
    cik         VARCHAR(10),
    exchange    VARCHAR(64),
    sector      VARCHAR(128),
    industry    VARCHAR(128),
    logo_url    TEXT,
    aliases     TEXT[]       NOT NULL DEFAULT '{}',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE watchlist_item (
    id          BIGSERIAL PRIMARY KEY,
    company_id  BIGINT       NOT NULL UNIQUE REFERENCES company (id) ON DELETE CASCADE,
    status      VARCHAR(16)  NOT NULL CHECK (status IN ('OWNED', 'WATCHING')),
    shares      NUMERIC(20, 6),
    cost_basis  NUMERIC(20, 6),
    notes       TEXT,
    added_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE article (
    id               BIGSERIAL PRIMARY KEY,
    provider         VARCHAR(32)  NOT NULL,
    provider_id      VARCHAR(255),
    url              TEXT         NOT NULL,
    url_hash         CHAR(64)     NOT NULL UNIQUE,  -- sha256 of canonical URL
    title            TEXT         NOT NULL,
    title_norm_hash  CHAR(64)     NOT NULL,         -- sha256 of normalized title, for syndication dedup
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

CREATE TABLE filing (
    id            BIGSERIAL PRIMARY KEY,
    company_id    BIGINT       NOT NULL REFERENCES company (id) ON DELETE CASCADE,
    accession_no  VARCHAR(32)  NOT NULL UNIQUE,
    form_type     VARCHAR(32)  NOT NULL,
    filed_at      TIMESTAMPTZ  NOT NULL,
    title         TEXT,
    url           TEXT         NOT NULL
);

CREATE INDEX filing_company_filed_idx ON filing (company_id, filed_at DESC);

-- Per provider (and optionally per company) polling state.
CREATE TABLE provider_cursor (
    id               BIGSERIAL PRIMARY KEY,
    provider         VARCHAR(32)  NOT NULL,
    company_id       BIGINT       REFERENCES company (id) ON DELETE CASCADE,
    last_fetched_at  TIMESTAMPTZ,
    last_success_at  TIMESTAMPTZ,
    last_error       TEXT,
    UNIQUE NULLS NOT DISTINCT (provider, company_id)
);
