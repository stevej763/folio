-- The full prompt sent to Claude and what came back, for reviewing replies that couldn't be used.
CREATE TABLE claude_exchange (
    id             BIGSERIAL PRIMARY KEY,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    purpose        VARCHAR(40) NOT NULL,
    model          VARCHAR(80) NOT NULL,
    max_tokens     INTEGER     NOT NULL,
    system_prompt  TEXT        NOT NULL,
    user_prompt    TEXT        NOT NULL,
    response       TEXT        NOT NULL,
    stop_reason    VARCHAR(20) NOT NULL,
    input_tokens   BIGINT      NOT NULL DEFAULT 0,
    output_tokens  BIGINT      NOT NULL DEFAULT 0
);

CREATE INDEX claude_exchange_created_idx ON claude_exchange (created_at DESC);
