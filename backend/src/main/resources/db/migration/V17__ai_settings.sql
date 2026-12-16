-- Which AI features are on, switched on the Account page. One row only. The API key and the caps stay in
-- the environment.
CREATE TABLE ai_settings (
    id               SMALLINT PRIMARY KEY CHECK (id = 1),
    filing_summaries BOOLEAN  NOT NULL DEFAULT FALSE,
    news_triage      BOOLEAN  NOT NULL DEFAULT FALSE
);

INSERT INTO ai_settings (id) VALUES (1);
