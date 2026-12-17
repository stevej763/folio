# Folio: Settings and Status split, implementation guide

This guide is for the coding agent. It covers **one pull request** that renames the Account page to Settings,
rebuilds the Status page, and changes which problems count in the header's health pill.

It is based on the review agreed with Steve on 17 December 2026:

- Mockups (4 artboards: Status and Settings, desktop light and phone dark):
  https://claude.ai/artifact/GU6aKGmQaduqfA5RvQVh3A
- Review doc with the reasoning: https://claude.ai/artifact/YXAVTQhZf5f2ebjt544iSY

Everything you need (copy, structure, rules) is written out below, so you can work from this file alone. Use the
mockups for spacing and look.

## The rule behind every change

**Settings is what you choose. Status is what the app is doing.**

- Settings holds every form and switch. It shows no errors or delivery results. Instead, a section with a health
  state shows a small chip that links to the matching card on Status.
- Status holds every health state, last-run time, queue and count, plus the actions that fix problems (Run now,
  Sync now, Sync bank holidays). It has no forms and no portfolio values.
- The header pill counts only problems Steve can act on. **Rate limits never count**, because they clear on their
  own (google-news hits them often).

## Ground rules

- Follow `CLAUDE.md`: create the worktree with `scripts/new-worktree.sh feature/settings-status-split`, commit in
  the stages below, and finish with `/finish-pr`. Don't push or open the PR without Steve's yes.
- Keep the Terminal direction in `docs/design.md`. Use tokens from `src/styles/tokens.css` and never raw values.
  Any new colour needs a light value and a dark value, and the dark palette is written twice, so keep both copies
  in step.
- Reuse `.panel`, `.panel-title`, `.state-pill[data-state]`, `.data-table`, `.table-wrap`, `.setting-row`,
  `.field` and `.check`. Add new classes to `pages.css`.
- Phone breakpoint stays `max-width: 720px`. Tap targets are at least 44 px on phones.
- Check both themes and every mock scenario with `npm run dev:mock`: `?mock=reset`, `empty`, `partial`, `error`,
  `down`, `slow` and `offline`.
- Before the PR, run `npm run lint && npm test && npm run build` and `npm run e2e` in `frontend/`. Also run the
  backend test for the email link (step 4).
- Screenshots: `npm run screenshots -- --changed`, and `npm run screenshots:emails`, because the email footer link
  changes.

---

## Commit 1: health rules and the header pill

### 1a. `src/lib/health.ts`

1. In `providerState`, a provider with `pausedUntil` becomes
   `{ key: 'limited', label: 'Rate limited' }`. Add `'limited'` to `ProviderStateKey` and drop `'paused'` from it.
   Add `resumesAt(p)`, which returns `formatLondonTime(p.pausedUntil)` for the Last run cell.
2. Add an attention model that Status, the pill and the More sheet all read from:

   ```ts
   export type AttentionArea = 'broker' | 'sources' | 'emails' | 'ai' | 'jobs'
   export interface AttentionItem {
     id: string // stable, e.g. 'source:companies-house'
     area: AttentionArea
     level: 'error' | 'warning'
     state: ProviderStateKey | 'paused' // drives the state-pill
     title: string // e.g. 'companies-house', 'Filing summaries'
     detail: string // one sentence, e.g. '3 companies failing to fetch since 10:12.'
     action?:
       | { kind: 'run'; provider: string }
       | { kind: 'sync-broker' }
       | { kind: 'sync-holidays' }
       | { kind: 'link'; to: string; label: string }
   }
   export function attentionItems(input: {
     ingest?: IngestStatus
     broker?: Trading212Status
     email?: EmailSettings
     summaries?: SummaryStatus
     triage?: TriageStatus
     holidays?: BankHolidays
     snapshots?: SnapshotStatus
   }): AttentionItem[]
   ```

   These are the rules, in this order:

   | Source | Counts when | Level | Action |
   | --- | --- | --- | --- |
   | Provider | enabled and its last run had `failures > 0` | error | Run now |
   | Provider | rate limited (`pausedUntil`) | **never counted** | – |
   | Broker account | `lastError`, or `orders`, `dividends` or `transactions` has `lastError` | error | Sync now |
   | Each email (daily and each round-up) | `emailState(...).key === 'errors'` | error | link to `/settings#email`, "Email settings" |
   | Filing summaries, News triage | enabled, configured and `pausedUntil` (out of credit) | warning | link to `/settings#ai`, "AI settings" |
   | Filing summaries, News triage | enabled, configured and `lastError` without `pausedUntil` | error | link to `/settings#ai` |
   | Bank holidays | `lastSync.error` | warning | Sync bank holidays |
   | Portfolio snapshot | `lastRun.skipped` is not empty | warning | none |

   For the provider detail, count that provider's cursors with `lastError` ("3 companies failing to fetch since
   10:12."). Take the time from the oldest `lastSuccessAt`, and fall back to "The last run failed." when no
   cursor has an error.
3. Rewrite `summariseHealth` on top of `attentionItems`. It returns `{ level, count }`, where `count` is the number
   of items and `level` is `error` if any item is an error, `warning` if any is a warning, and otherwise `ok`. It
   stays `unknown` until ingest and broker have loaded.
4. Unit tests in `health.test.ts`. Update the existing `'paused'` case (line 49) to `'limited'`, then add:
   all OK; one provider rate limited (count 0, level ok); one provider erroring; a broker orders error; a failing
   round-up; AI out of credit (warning); a bank holiday sync error; a skipped snapshot; and data not loaded yet.

### 1b. `src/hooks/useSourceHealth.ts`

Rename it to `useHealth.ts` (`useHealth()`). It reads all seven queries and returns
`{ level, count, items, rateLimited: ProviderInfo[] }`. It still returns `{ level: 'error', count: 0 }` when
ingest or broker fails to load. Update every import.

### 1c. Pill and phone labels

| Place | ok | count > 0 | unknown | status failed to load |
| --- | --- | --- | --- | --- |
| `HealthPill` text | All running | N to fix | Status | Status unavailable |
| `HealthPill` aria-label | Status: all running | Status: N to fix | (text) | Status: unavailable |
| `PhoneBarTools` aria-label | Status: all running | Status: N to fix | Status | Status: unavailable |
| More sheet `HealthBadge` | All running | N to fix | (none) | Unavailable |

`data-level` keeps driving colour: green dot when ok, amber when the worst item is a warning, and red when there is
an error. Update `HealthPill.test.tsx`, which asserts "need attention" on lines 72 to 103, and any
`PhoneBarTools` and `MoreSheet` tests.

---

## Commit 2: the Settings page

### 2a. Route and redirect

- Rename `pages/AccountPage.tsx` to `pages/SettingsPage.tsx`. The route is `/settings`.
- `/account` redirects to `/settings` and keeps the hash (`/account#email` → `/settings#email`). Use a small
  component that reads `useLocation().hash` and renders `<Navigate replace>`. Emails already sent link to
  `/account`, so the redirect must stay.
- Keep the existing scroll-to-hash effect.

### 2b. Layout

Desktop is a two-column `flex-wrap: wrap` row:

- **Section nav** (`nav aria-label="Settings sections"`), 180 to 220 px wide, a bordered list of five links, each 36
  px tall. The section in view gets `aria-current="true"`, the `--surface-2` background and a 2 px inset bar in
  `--accent` on the left. Use an `IntersectionObserver` and fall back to the first section. Next to "News &
  filings", show a 7 px dot in the AI chip's colour when that chip isn't OK. Make it `position: sticky` below the
  header.
- **Content**: `flex: 999 1 560px; min-width: 0; max-width: 880px`, with the sections stacked and `--space-3`
  between them.

On phones, the nav becomes a row of pill-shaped anchor chips (32 px tall, radius 16 px, which is the one allowed
exception to `--radius`, so add a token `--chip-radius`). It is sticky under the phone header, scrolls sideways and
hides its scrollbar. The active chip uses `--accent` with `--accent-text`.

Page header: `<h1>Settings</h1>` and "How Folio works for you. To see whether it's all running, go to
[Status](/status)."

### 2c. Sections, top to bottom

Each is a `.panel` with an `id` and a `.panel-title` h2.

1. **General** (`id="general"`): the Theme row as today (`ThemeToggle large`, with the hint "System follows your
   device's light or dark setting.").
2. **Portfolio** (`id="portfolio"`, with `id="projection"` kept on the form wrapper so `/settings#projection`
   still works): `ProjectionSettingsForm`, unchanged. Title meta: "Projection on the Performance page".
3. **Emails** (`id="email"`): `DailyEmailSettingsForm`, with these changes:
   - **Remove** the two status blocks at the end of the form: the `lastError`/`lastSent` paragraph and the
     round-up `failures` paragraphs (around lines 221 to 231). Keep the test-send success and error messages,
     because they answer the button just pressed.
   - Title chip, right-aligned: a `state-pill` link to `/status#emails`. It reads "All sending" (ok), "N failing"
     (errors), "Off" (nothing enabled or mail not configured), and ends with " · Status ›".
4. **News & filings** (`id="news"`, with `id="ai"` kept on the AI block): `AiSettingsForm`, then a divider, then
   **Blocked publishers**, moved here from `StatusPage` as its own component `components/BlockedPublishers.tsx`.
   - Show the blocklist as removable chips. Each is a `li` holding the name and an icon button with
     `aria-label="Unblock <name>"`. **Keep the `ul.blocked-publishers` and `li` classes**, because
     `e2e/actions.e2e.ts` and `status-and-watchlist.e2e.ts` select them.
   - Then the add form, as today (input with `aria-label="Publisher to block"`, then Block).
   - Title chip: links to `/status#ai`. It reads "All OK", "Summaries paused" or "Triage paused" (out of credit),
     "AI error", or "Off".
5. **Account** (`id="account"`): a row with a 36 px initial circle, the username, "Trading 212: " plus
   `accountNames(broker)` when configured, and a **Sign out** button (`--down` text, accessible name exactly
   "Sign out"). Then a divider and `ChangePasswordForm`. On phones, the password form sits in a `<details>`
   headed "Change password".

### 2d. Tests

- Rename and extend the Account page tests, plus `e2e/account.e2e.ts` (go to `/settings`, and add one test that
  `/account#email` lands on `/settings#email`).
- Add a unit test that Blocked publishers renders on Settings, and move the block/unblock assertions from
  `StatusPage.test.tsx` (around line 248) here.

---

## Commit 3: the Status page

Rebuild `pages/StatusPage.tsx`. Split the cards into `components/status/*.tsx` so the page file stays small.

### 3a. Layout

- Page header: `<h1>Status</h1>`, "What the app is doing right now. To change how anything works, go to
  [Settings](/settings).", and on the right, in mono `--fs-xs`, "Checked N min ago" from the newest
  `dataUpdatedAt` of the queries.
- Then **To fix** at full width.
- Then a grid (`.status-grid`, `repeat(2, minmax(0, 1fr))`, gap `--space-3`) in this order: Broker sync, Emails,
  **Sources (spans both columns)**, AI, Background jobs. It becomes one column at `max-width: 1000px`.
- Each card is a `.panel` with an `id` (`broker`, `emails`, `sources`, `ai`, `jobs`). Its title bar holds the
  name, a `state-pill` for the card's worst state, and on the right either muted meta text or a "… settings ›"
  link to the matching Settings section.

### 3b. To fix (`id="to-fix"`)

- It uses `useHealth().items`, errors first.
- With items, the panel has a `--warning-border` border and a `--warning-bg` title bar reading "To fix (N)". Each
  row holds the state-pill, the title in mono 600, the detail, and the action on the right: a button for run,
  sync-broker or sync-holidays (wired to the existing mutations), or a link. An error from a source also shows a
  "Details" link to `#sources`.
- With no items, it collapses to one line in a plain panel: a green `state-pill` "OK" and "Everything is
  running."
- When `rateLimited` is not empty, add a muted footer line: "Rate limits clear on their own, so they are not
  listed here. google-news resumes at 12:30." For several providers, list them: "google-news and yahoo-rss resume
  by 12:45." (the latest time).

### 3c. Broker sync (`id="broker"`)

- Title: "Broker sync", pill, and the meta "Trading 212".
- Not configured: today's setup text.
- Table columns: Account (row header), State (Syncing, Errors, OK or Waiting, worked out as today), Last synced,
  Positions. **Drop Invested, Cash, Total and History**, because the Dashboard summary already shows them.
- Errors: below the table, a list of each account's error lines (worked out as today), in `--bad`.
- Footer: a Sync now button and "Every 15 min in UK business hours. Orders and dividends hourly."
- Unmatched holdings: a `<details>` with the summary "N holdings not matched to a listing" in `--warning-text`.
  The body is today's explanation and list.
- `SnapshotNote` moves to Background jobs.

### 3d. Emails (`id="emails"`)

- Title: "Emails", pill (the worst `emailState` among the enabled emails), and the link "Email settings ›" to
  `/settings#email`.
- Table rows: Daily update, then each item of `ROUNDUPS`. Columns: Email (row header), State, Last sent, Next.
- **Next**: add `nextSend(kind, settings, holidays, now)` to `lib/emails.ts`, with unit tests.
  - Daily: the next weekday at `sendTime` that isn't `holidays.next.day`.
  - Weekly: the next Saturday. Monthly: the 1st of the next month. Yearly: 1 January.
  - Format it like "Fri 18 Dec, 07:00" for daily and "Sat 19 Dec" for the others. Show "–" when the email is
    off or mail isn't configured.
- An email that is failing gets its `lastError` and attempt time as a second line in `--bad` under its row.
- Footer: "Skips bank holidays. Next: <title>, <day>." Show "No bank holidays known yet." when none are known.
  When something is failing, add the retry note that exists today.

### 3e. Sources (`id="sources"`)

- Title: "Sources", then pills for the counts that apply ("1 error", "1 rate limited"), and the meta "News and
  filings, since the app started".
- Table rows: only **enabled** providers, errors first, then in today's order. Columns: Source, Type, State, Last
  run, New, Failed, and a hidden-label Actions column holding Run now.
  - Rate limited: a grey `state-pill` (`data-state='limited'`: style it like `off`, and remove the amber
    `paused` style from `pages.css` line 797). The Last run cell reads "resumes 12:30". Run now stays, because it
    lifts the pause.
  - Error rows have a `--bad-bg` background on every cell.
  - New in `--accent` 600 when above 0. Failed in `--bad` 600 when above 0.
- **Show all counts**: a quiet button in the footer toggles the Companies, Fetched, Duplicates, Not relevant and
  Blocked columns back in (today's `Count` cells). Keep the state in `?counts=all`.
- **Problems are merged in**: under the table, one bordered box per provider that has cursors with `lastError`.
  Its heading is "<provider>: N companies failing" in `--bad`, over today's problems table (Company, Error, Last
  tried, Last worked).
- Footer: "N sources are off: a, b, c." for disabled providers, then the counts toggle.
- On phones, each provider is a 44 px row: the name in mono, muted "3m · 4 new" (or "resumes 12:30"), and the
  pill. An error row shows its companies and error as a second line.

### 3f. AI (`id="ai"`)

- One card replaces Summaries and News triage. Title: "AI", the worst pill, and the link "AI settings ›" to
  `/settings#ai`.
- Table rows: Filing summaries and News triage. Columns: Feature (row header), State, Waiting, Today, Cost.
  - State is Off, Paused (out of credit), Errors (`lastError`) or OK.
  - Today reads "40 / 200 filings" for summaries and "18k / 200k tokens" for triage, using compact thousands.
  - Cost is "$0.21", to 2 decimal places.
- An Off row says "Off" with the link "Switch on in Settings", or the API key note when not configured, as
  `AiOff` does today.
- Footer: "Filing summaries: X done, Y skipped, Z failed. Model: <model>." plus any `lastError` lines in `--bad`.

### 3g. Background jobs (`id="jobs"`)

- Table columns: Job (row header), Runs, Last run, State.
  - Portfolio snapshot: "Nightly, just after midnight", the latest snapshot date and the number of days kept.
    State is OK, or a warning with "Skipped …" as a second line.
  - Bank holidays: "Daily, from GOV.UK", "N days ago" plus a quiet "Sync" button, and the state OK or Errors with
    the error as a second line.
  - Article clean-up: "Nightly, 03:30", the last run date and "N deleted".
- Footer: "Stored: 18,402 articles (96 kept), 3,110 filings. Articles older than N months are deleted unless
  kept."

### 3h. Tests

Rewrite `StatusPage.test.tsx` against the new cards:

- Use the heading "Broker sync", not "Trading 212" (line 160).
- The email panel now links "Email settings" to `/settings#email` (line 196).
- Problems are found inside `#sources` (lines 217 to 219).
- google-news reads "Rate limited" (line 213).
- Blocklist assertions have moved to Settings.
- Add tests for: To fix listing an error and an AI pause but not a rate limit; the empty state; the
  Show all counts toggle; and a broker without Invested, Cash or Total.

In `e2e/status-and-watchlist.e2e.ts`, replace the "Stored data" heading check with Background jobs, and move the
blocked-publishers check to `/settings`. Do the same for the blocklist step in `e2e/actions.e2e.ts`, which today
opens Status to unblock.

---

## Commit 4: shell, links and docs

- `UserMenu`: the menu item becomes **Settings**, linking to `/settings`. Update `UserMenu.test.tsx`, which looks
  for the link named "Account".
- `MoreSheet`: the rows are Status (with the badge), **Settings** (a sliders icon, linking to `/settings`), Theme
  and Sign out. Remove the "Account and password" and "Projection settings" rows.
- `TabBar`: More is active on `/status`, `/settings` and `/company/*`.
- `ProjectionPanel.tsx:105`: link to `/settings#projection`.
- Backend: `EmailWriter.java:278` links "Email settings" to `appUrl + "/settings#email"`. Update its test and run
  `scripts/check.sh backend --tests '*EmailWriter*'`.
- `e2e/content-security-policy.e2e.ts` and `e2e/mobile.e2e.ts`: add `/settings` to the route lists and keep
  `/account`, which redirects.
- `scripts/screenshots.mjs`: rename the `account` entry to `settings`, with the path `/settings` and the source
  `src/pages/SettingsPage.tsx`.
- `docs/design.md`:
  - Header: the pill reads All running or N to fix, and rate limits don't count.
  - The account menu holds Settings and Sign out.
  - Add a short "Settings and Status" section stating the rule, the card list and the chip-to-card links.
  - Add the `limited` state-pill.

## Done when

- [ ] A rate-limited provider alone leaves the pill green, reading "All running", on desktop and phone.
- [ ] An erroring source shows a red "1 to fix", a row in To fix with Run now, and a box under Sources listing
      its companies.
- [ ] AI out of credit shows an amber "1 to fix" and a To fix row linking to `/settings#ai`.
- [ ] Settings has five sections, the section nav works by mouse and keyboard, and the phone chips scroll.
- [ ] `/account`, `/account#email` and `/account#projection` all land on the right Settings section.
- [ ] No form remains on Status, and no error or delivery result appears on Settings except in the title chips.
- [ ] Every mock scenario looks right in both themes at 390 px and 1280 px.
- [ ] Lint, unit tests, build, e2e and the EmailWriter backend test pass.
