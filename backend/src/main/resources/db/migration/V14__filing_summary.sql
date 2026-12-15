-- AI summaries of filings, and the work queue that produces them.
ALTER TABLE filing
    ADD COLUMN summary                TEXT,
    ADD COLUMN summarised_at          TIMESTAMPTZ,
    ADD COLUMN summary_model          VARCHAR(64),
    ADD COLUMN summary_prompt_version INTEGER;

CREATE TABLE filing_summary_job (
    id            BIGSERIAL PRIMARY KEY,
    filing_id     BIGINT      NOT NULL UNIQUE REFERENCES filing (id) ON DELETE CASCADE,
    status        VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'DONE', 'SKIPPED', 'FAILED')),
    attempts      INTEGER     NOT NULL DEFAULT 0,
    last_error    TEXT,
    input_tokens  BIGINT      NOT NULL DEFAULT 0,
    output_tokens BIGINT      NOT NULL DEFAULT 0,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
