-- AI triage of news: how relevant each article is to each company, and which articles report the same story.
ALTER TABLE article
    ADD COLUMN story_id BIGINT;                       -- shared by reports of one story; null until grouped

CREATE INDEX article_story_idx ON article (story_id) WHERE story_id IS NOT NULL;

ALTER TABLE article_company
    ADD COLUMN ai_relevance    VARCHAR(10) CHECK (ai_relevance IN ('MAIN', 'AFFECTS', 'MENTION', 'UNRELATED')),
    ADD COLUMN triaged_at      TIMESTAMPTZ,
    ADD COLUMN triage_attempts INTEGER NOT NULL DEFAULT 0;

CREATE INDEX article_company_untriaged_idx ON article_company (company_id) WHERE triaged_at IS NULL;

-- One row per request to the model, for the daily cap and the Status page.
CREATE TABLE triage_call (
    id             BIGSERIAL PRIMARY KEY,
    called_at      TIMESTAMPTZ NOT NULL,
    articles       INTEGER     NOT NULL,
    input_tokens   BIGINT      NOT NULL DEFAULT 0,
    output_tokens  BIGINT      NOT NULL DEFAULT 0,
    model          VARCHAR(64),
    prompt_version INTEGER     NOT NULL,
    error          TEXT
);

CREATE INDEX triage_call_at_idx ON triage_call (called_at);
