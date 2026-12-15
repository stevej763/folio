# Plan: Claude summaries for FCA RNS filings (MVP)

Status on 15 December 2026: **built** on `feature/llm-summaries`. The rest of this file is the plan as written.

## Where to work

- Worktree: `/Users/stevejones/dev/finance/trading/.claude/worktrees/llm-summaries`
- Branch: `feature/llm-summaries` (from `origin/main` at `2600e34`), already created, dependencies installed
- Ports: backend 8084, Vite 5176
- `.env` has `ANTHROPIC_API_KEY` (copied into the worktree). Use it, never read or print it. The account has credit.
- Follow `CLAUDE.md`: commit in stages, run the checks, open a PR against `main`, don't merge.

## Goal and scope

A two-to-three-sentence AI summary under each FCA RNS filing, for companies owned or watched, shown in the feed
and on the company page. Model: Haiku 5.5 (`claude-haiku-5-5`).

Out of scope: SEC (the user owns no US shares yet), Companies House (mostly scans with no text), PDF text
extraction, Sonnet switching, news relevance scoring, summaries in the daily email, Batch API.
SEC and Companies House filings stay in the feed, without summaries.

## Build (suggested commit order)

1. **Dependency, config, client.** Add `com.anthropic:anthropic-java` (check the current version and builder API
   in the official docs; don't write it from memory). `AppProperties` gets
   `Claude(enabled, apiKey, model, maxInputChars 12000, maxOutputTokens 300, dailyItemCap, dailyTokenCap,
   backfillDays 7)`. Suggested caps: 100 items and 500,000 tokens a day. `enabled` defaults to false.
   New package `app.folio.summary`; `ClaudeClient` is the only class that touches the SDK. It returns text and
   token usage, disables thinking, sends no temperature/top_p/top_k, and never logs the key or filing text.
   It exists even without a key and reports `configured()`. Mock it in `IntegrationTest`.
2. **Migration `V14__filing_summary.sql`.** On `filing`: `summary`, `summarised_at`, `summary_model`,
   `summary_prompt_version`. New `filing_summary_job` (`filing_id` unique, status
   PENDING/DONE/SKIPPED/FAILED, `attempts`, `last_error`, `input_tokens`, `output_tokens`, `updated_at`).
3. **Text fetching.** RNS only: download the artefact and turn HTML into text (jsoup, or a small stripper), cut
   to `maxInputChars`. PDF or under 200 characters of text means SKIPPED. Add the download method to
   `FcaNsmClient` (already mocked in tests) so it shares that client's rate limiter and User-Agent.
   Never fetch in the ingest path. Keep a small interface so SEC can be added later.
4. **Service and sweeper.** A listener on `FilingsIngested` only inserts job rows: PENDING for non-noisy
   FCA_NSM filings of watchlist companies (OWNED or WATCHING), then nudges the sweeper. One `@Scheduled` sweep
   drains PENDING and FAILED with `attempts < 3`, four at a time, newest first, within the daily caps. At a cap,
   leave rows as they are and log once. No backfill older than `backfillDays`. A missing key,
   `enabled=false`, a failed fetch or a failed call leaves ingest and feed unaffected.
5. **Feed and company page.** `FeedItem` gains nullable `aiSummary` (`summary` is already the news snippet).
   `FeedService.filings()` selects it. Show it under the title in `FeedList.tsx` and `CompanyPage.tsx`,
   labelled AI-generated. Update mocks with one summarised and one unsummarised filing. Allow for text over
   70 words.
6. **Status page.** Summaries block: counts by status, last error, paused-until, tokens and estimated cost
   today ($0.10 in, $0.50 out per million tokens).
7. **Docs and env.** `ANTHROPIC_API_KEY` and the enable flag in `.env.example` and `docs/DEPLOYMENT.md`; check
   `compose.yaml` passes them to the app. Mention the Console spend limit ($5 a month; the user sets it).
   Fix the `FilingsIngested` javadoc ("SEC filings" should be all filings).

## Prompt (version 1)

System:

> You summarise regulatory filings for a private investor who owns or watches the company. Use only the text
> provided. Say what happened and what it means for a shareholder, with the key figures. No investment advice.
> No preamble and do not restate the title or company name as an opening. If the text is routine, say so
> plainly. If it does not contain enough to tell, reply exactly INSUFFICIENT. Answer in two or three
> sentences, at most 70 words. Do not add up or calculate totals or percentages yourself: quote only figures
> the text states, or list the parts. Write dates like 8 December 2026 and use British English.

User message: `Company: …\nFiling type: …\nTitle: …\n\n<text>`

`INSUFFICIENT` means SKIPPED, with nothing shown. Also check the stop reason (refusal, max_tokens).

## Low-value filings

A blank proxy form, an "annual report published" notice and a tiny share issue each got a summary that added
little. Skip the `Proxy Form` type. Be careful with the other two: `Annual Financial Report` and
`Issue of Equity` also cover real reports and large placings, so don't skip them by type. A prompt line telling
the model to reply INSUFFICIENT for bare publication notices is one option (untested).

## What the bake-off showed

Scripts are in `scripts/bakeoff/` (see its README).

- Haiku 5.5 costs about $0.40 per 1,000 filings; Sonnet 5.5 about $8.25.
- The first 12,000 characters of an RNS carry the headline figures, even for 150,000-character results.
- Without the no-calculation rule Haiku added Apple's bond tranches wrongly 8 times in 8; with it, 0 in 8.
- On 20 UK announcements with the final prompt, every figure appeared in the source and dates were British.
  Wording was not checked claim by claim. Some ran long (up to 106 words).
- Running out of credit returns **400 `invalid_request_error`** with "credit balance is too low", the same type
  as a bad request. Detect the message and pause until tomorrow; don't count an attempt or mark FAILED.
- The system prompt is under Haiku's 512-token caching minimum, so a cache marker would do nothing.
- One set of results appeared twice in NSM (HTML and PDF). Skipping PDFs covers that case.

## Code facts found so far

- `FilingStore.store()` publishes `FilingsIngested(ids)`. `FeedStream` consumes it with
  `@TransactionalEventListener(fallbackExecution = true)`, not `@Async @EventListener`. A summary listener
  should run after commit too, and do its own transaction for the job rows.
- `FeedItem` is a record built in two places in `FeedService` (`news()` and `filings()`).
- Filings reach the feed through `join watchlist_item`, filtered by `not f.noisy` by default.
- `IngestController` serves `/api/admin/ingest/status` (providers and cursors).
- `IntegrationTest` holds every `@MockitoBean`; add the `ClaudeClient` mock there only.
- `AppProperties` is one record bound to `app.*`; adding a component may need `TestProps` updating.
- The dev database is empty; real data is on the home server.

## Tests

No real time and no real API. Job rows only for eligible filings; sweep stores summary and usage; a second sweep
makes no call; disabled or no key leaves ingest and feed working; failure then retry; daily cap stops calls;
billing error pauses; feed JSON carries `aiSummary` or null; fetcher tests use canned HTML. Give the sweeper an
injectable clock and trigger. Clean rows in `@AfterEach`.

Then `scripts/check.sh all`, and `npm run screenshots -- --changed` (commit images, paste
`docs/design/screens/before-after.md` into the PR). The PR should call out the migration and new env vars.
