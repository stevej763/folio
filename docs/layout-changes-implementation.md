# Folio layout changes: implementation guide

This guide is for the coding agent making the layout changes agreed in the December 2026 design review. It covers
**two pull requests, desktop first, then mobile**. Each PR follows the workflow in `CLAUDE.md`: its own worktree
and branch, commits in stages, checks, then a PR against `main`.

The mockups are on the review canvas: https://claude.ai/code/artifact/68b3a651-8aa8-4a7f-8a6c-c06a41206653.
The measurements, copy and behaviour you need are all written out below, so you can work from this file alone.

## Ground rules for both PRs

- **Keep the Terminal direction** (`docs/design.md`): mono figures with tabular numbers, amber marks filings, a dark
  header in both themes, square corners, and colour never the only signal for gains and losses.
- **Use tokens, never raw values**, in component CSS (`src/styles/tokens.css`). New tokens are listed where they
  are needed. Any new colour must have a light and a dark value, and the dark palette is written twice in
  `tokens.css` (`[data-theme='dark']` and the `prefers-color-scheme` block): keep the two in step.
- **Check both themes and every mock scenario** with `npm run dev:mock`: `?mock=reset`, `empty`, `partial`,
  `error`, `down`, `slow`, `offline`.
- **Keep the class names the tests rely on**: `.feed`, `.feed-item`, `.blocked-publishers li`, and anything else
  you find in `e2e/` or `*.test.tsx` when you grep. If a test selector has to change, change the test in the same
  commit and say why in the PR.
- **Accessibility**: real `<button>`/`<a>` elements; every icon-only button has an `aria-label`; tap targets are
  at least 44×44 px on phones; focus stays visible (the existing 2 px amber `:focus-visible`); text meets 4.5:1 in
  both themes.
- The phone breakpoint stays **`max-width: 720px`**. Desktop means wider than that.
- Run `npm run lint && npm test && npm run build` in `frontend/` before each PR. Run `npm run e2e` too, because
  both PRs change user-facing flows.

---

# PR 1: desktop

Branch `feature/desktop-layout-tidy`. Suggested commits, in order: D1 (health summary), D2 (header and account
menu), D3 (holdings table), D4 (sync status in the title bar), D5 (feed filters and day groups), D6 (docs and
screenshots).

## D1. A shared "source health" summary

The header (D2) and the phone top bar (PR 2) both need to know whether any source needs attention.

1. `StatusPage.tsx` works out each provider's state inline (`Off (not configured)` / `Paused until …` /
   `Errors` / `OK` / `Waiting for first run`). Move that into `src/lib/health.ts` as
   `providerState(p: ProviderInfo): { key: 'off' | 'paused' | 'errors' | 'ok' | 'waiting'; label: string }`, and use
   it from `StatusPage`. The rendered output must not change.
2. In the same file add `summariseHealth(ingest?: IngestStatus, broker?: Trading212Status)`, returning
   `{ level: 'ok' | 'warning' | 'error' | 'unknown'; count: number }`:
   - `error` for each enabled provider whose last run had `failures > 0`, and each broker account with
     `lastError`.
   - `warning` for each enabled provider that is paused.
   - `level` is the worst level found. `count` is the number of sources counted as `error` or `warning`.
   - `unknown` while either query is pending or failed.
3. Add a `useSourceHealth()` hook (in `src/hooks/`) that combines `useIngestStatus()` and `useTrading212Status()`.
4. Unit-test `summariseHealth` with these cases: all OK, one paused, one erroring, a broker error, and data not
   loaded yet.

## D2. Header: health pill and account menu, theme toggle off the header

Current header: `FOLIO · DASHBOARD WATCHLIST PERFORMANCE DIVIDENDS ··· STATUS [SYSTEM|LIGHT|DARK] steve Sign out`.
Proposed: `FOLIO · DASHBOARD WATCHLIST PERFORMANCE DIVIDENDS ··· [● 2 sources need attention] [(S) steve ▾]`.

1. **Remove `<ThemeToggle />` from the header** in `App.tsx`. The theme is set once, and the Account page already
   has it (Appearance panel). Delete the `.app-header .theme-toggle*` rules from `shell.css`, but keep the
   `.theme-toggle` base styles.
2. **Take Status out of the nav.** Remove the `nav-utility` `NavLink`. Add a `HealthPill` component in its place,
   in `.header-tools`:
   - It is a `NavLink` to `/status`, 26 px tall, mono `--fs-xs`, `--radius`, with a 7 px dot before the label.
   - `ok`: label "Status", dot `--header-up`, text `--header-muted`, border `--header-border`.
   - `warning`: label "1 source needs attention" / "N sources need attention", dot and text `--header-accent`.
     Background is a new header token, `--header-warning-bg` (`#2b1f08`), with border `--header-warning-border`
     (`#5a4718`). Header tokens are the same in both themes, so add each once.
   - `error`: the same layout in red: text and dot `--header-down`, background `--header-error-bg` (`#351515`).
   - `unknown`: label "Status", grey dot.
   - When on `/status`, it gets `aria-current="page"` and the same 2 px amber underline as the active nav links.
3. **Account menu.** Replace `UserMenu`'s link plus Sign out button with one disclosure button:
   - The button is 30 px tall with a 1 px `--header-border` border. Inside: a 22 px circle (background
     `--header-border`) holding the username's first letter in upper case, then the username in mono `--fs-sm`,
     then a 12 px chevron. Its accessible name is "Account menu".
   - Clicking it toggles a menu (`aria-expanded`, `aria-controls`) positioned under its right edge, 200 px wide,
     on `--header-bg` with a `--header-border` border. It holds two items, 36 px tall: **Account** (a link to
     `/account`) and **Sign out** (a button; keep the accessible name exactly "Sign out").
   - The menu closes on Escape (focus goes back to the button), on a click outside it, and on route change.
   - Put the open/close logic in a small reusable `useDisclosure()` hook: D5 and PR 2 use the same pattern.
4. Update the tests that click Sign out directly, so they open the menu first: `e2e/sign-out.e2e.ts` and
   `src/components/AuthFlow.test.tsx`.

## D3. Holdings table: one value column, full names, weight

Today's columns are `Company | Shares | Price | Today | Value | Value (£) | Gain (£) | Gain %`. The Value and
Value (£) cells are identical for every London row.

New columns: `Company | Shares | Price | Today | Value (£) | Weight | Gain (£) | Gain %` (still 8 columns, so the
group row's `colSpan={8}` stays).

1. **Remove the `col-native` column** from the header, the skeleton and `HoldingRow`. In the Value (£) cell, when
   `h.currency !== 'GBP'`, add a second line: `<span className="value-native">{formatMoney(h.value, h.currency)}</span>`,
   displayed as a block in `--fs-xs` `--text-muted`. The AAPL row reads `£5,178.27` over `US$6,710.00`.
2. **Weight column**, after Value (£):
   - Weight is `h.valueGbp / data.totals.valueGbp`, the share of the whole portfolio. Use the whole-portfolio
     total even while filters are on, so a holding's weight doesn't change when you filter.
   - Show it as a percentage with one decimal place (`formatPercent(x, false)`). Put a 32×4 px bar in front of
     it, track `--border`, fill `--link`, with the fill width set by an inline `--w` custom property: no raw
     colours inline.
   - Show `–` when either value is missing.
   - Subtotal rows show the group's weight (the sum of its rows). The Total row shows the sum of the rows shown:
     100.0% when not filtering.
   - Header text "Weight", left-aligned.
3. **Subtotal and Total rows**: the label `th` spans the four columns before Value (£), so `colSpan={4}` (it is
   5 today). `TotalCells` renders Value (£), Weight, Gain (£) and Gain %.
4. **Full company names**: remove any `max-width` / `text-overflow: ellipsis` on `.holdings .company-name` and
   `.cell-company` in `dashboard.css` so names wrap. Give `.cell-company` a `min-width: 220px`. Leave the names as
   the API returns them.
5. Keep `data-label` on every cell (the phone layout still uses them until PR 2): Value (£), Weight, Gain (£),
   Gain %.
6. Update `HoldingsTable.test.tsx`: the column headers, US$ shown only on US rows, the weight values, and the
   subtotal and total weights.

## D4. Sync status moves into the Holdings title bar

The "TRADING 212 · STOCKS ISA synced 4m ago Sync now" line currently sits under the summary figures. Move it into
the right-hand side of the Holdings panel's title bar.

1. A button inside an `<h2>` is invalid, so change the title bar's markup for this panel to
   `<div className="panel-title"><h2 id="holdings-heading">Holdings</h2><div className="panel-meta">…</div></div>`.
   Add `.panel-title > h2 { margin: 0; font: inherit; letter-spacing: inherit; }` so it looks the same as before.
   `.panel-meta` already pushes itself right with `margin-left: auto`.
2. Give `BrokerSyncBar` a `variant?: 'inline' | 'title'` prop. The `title` variant renders only the source
   (`TRADING 212 · STOCKS ISA`, mono uppercase), the muted "synced 4m ago" (or "Syncing…" / "not synced yet") and a
   compact **Sync now** button 22 px tall. It doesn't render sync errors.
3. `DashboardPage` renders `<BrokerSyncBar variant="title" />` in the Holdings `panel-meta`.
4. `PortfolioSummary` stops rendering `<BrokerSyncBar />` when there are holdings. It still shows sync errors
   (`role="alert"`, as today) under the figures. Pull those into a small `SyncErrors` component. The no-holdings
   case keeps the full inline bar.

## D5. Latest feed: one row of filters, and items grouped by day

Today the Latest panel has two rows of controls: three selects, then three checkbox chips plus search.

1. **One toolbar row** in `FeedList`: `[Market ▾] [Companies ▾] [Type ▾] [Filters (n) ▾] [search]`.
   - Selects and the Filters button are 28 px (`--control-h`). Search takes the remaining width
     (`flex: 1 1 140px`). The row may wrap at narrow widths.
   - **Filters** is a disclosure button (using `useDisclosure()` from D2). It opens a popover anchored under it,
     on `--surface` with a `--border-strong` border, holding the three existing checkboxes with their current
     labels and `title` help text: Show routine filings, Weaker matches, Kept only.
   - When any of the three is on, the button reads "Filters" plus a count badge (mono `--fs-2xs`, `--accent`
     background, `--accent-text`), and takes the accent outline used for checked chips today
     (`.chip:has(input:checked)`).
   - The popover closes on Escape or an outside click.
   - On the Company page (`showStatusFilter={false}`), the row is `[Type ▾] [Filters ▾] [search]`.
2. **Group items by London calendar day.**
   - Add `londonDayKey(iso)` and `formatLondonClock(iso)` (`HH:mm`, en-GB, Europe/London) to `lib/format.ts`,
     with tests that cover the clock change (BST/GMT).
   - Before each new day, render a heading row as `<li className="feed-day">` inside the same `ul.feed-items`.
     The heading reads `Today · Mon 14 Dec`, `Yesterday · Sun 13 Dec`, or `Fri 12 Dec` for older days. Style: mono
     `--fs-2xs`, 600, uppercase with `--label-tracking`, `--text-muted`, `--surface-2` background, bottom border.
     It must not use the `feed-item` class, because tests count `.feed-item`s.
   - Inside a group, each item's `<time>` shows `formatLondonClock` only. Keep `dateTime` and add a `title` with
     the full `formatLondonTime`.
3. Update `FeedList.test.tsx` for the new toolbar and the day headings.

## D6. Docs and screenshots

- `docs/design.md`: update the header description (health pill, account menu, theme only on Account), the
  holdings conventions (one £ value column, US$ second line, Weight), and the feed conventions (Filters popover,
  day groups).
- Regenerate the desktop screenshots in `docs/design/screens/` at 1440 px in both themes.

## PR 1 acceptance

- At 1440 px, no company name in the holdings table is truncated. The table has no duplicate value column, and
  AAPL shows both US$ and £.
- The header has no theme toggle. With `?mock=error` the pill reads in red; with `?mock=reset` and one paused
  provider it reads amber ("1 source needs attention").
- Account menu: opens with keyboard and mouse, closes on Escape and outside click, and Sign out works (unit and
  e2e tests).
- The Latest panel has exactly one row of controls when the popover is closed.
- Lint, unit tests, build and e2e all pass. The PR description lists what changed, how it was tested, and before
  and after screenshots.

---

# PR 2: mobile (≤ 720 px)

Branch `feature/mobile-navigation`, from `main` after PR 1 is merged. If PR 1 isn't merged yet, branch from it and
say so in the PR. Suggested commits: M1–M3 (shell: tab bar, top bar, More sheet), M4 (dashboard switch), M5
(holdings list), M6 (filters), M7 (feed actions), M8 (company tabs), M9 (wide tables), M10 (tests, docs and
screenshots).

None of this may change the desktop layout. Put new styles inside `@media (max-width: 720px)`, or hide the new
elements above that width.

**New tokens**:

| Token | Value |
| --- | --- |
| `--topbar-h-phone` | 48px |
| `--strip-h-phone` | 28px |
| `--tabbar-h` | 64px |
| `--touch` | 44px |
| `--sheet-radius` | 10px |

The sheet radius is a deliberate exception to the 2 px radius; note it in `design.md`.

## Why

Measured at 390×844 with the mock data:

- The nav links are 11 px uppercase text in 33 px tall targets.
- Five links don't fit, so **Status ends at x = 419, past the 390 px screen edge**. This is why the
  `mobile.e2e.ts` "fits the phone screen" tests fail today.
- The sticky header is about 150 px tall.
- The dashboard is about 4,400 px long: each holding is a ~210 px card, so the Latest feed starts below all
  seven of them.
- The Status page's Trading 212 table is 765 px wide, and the Dividends payments table is 392 px wide.

## M1. Bottom tab bar

1. Add a `TabBar` component, rendered in `App.tsx` after `<main>`, as `<nav className="tab-bar" aria-label="Main">`.
   Hide `.app-nav` at ≤ 720 px (`display: none`, which also removes it from the accessibility tree), and hide
   `.tab-bar` above 720 px.
2. There are five equal cells (`grid-template-columns: repeat(5, minmax(0, 1fr))`):
   - Dashboard `/`, Watchlist `/watchlist`, Performance `/performance` and Dividends `/dividends` are `NavLink`s
     (`end` on Dashboard).
   - **More** is a `<button>` that opens the More sheet (M3). It shows as active when the route is `/status`,
     `/account` or `/company/*`. Use the router's location for this, not `NavLink`.
3. Each cell is a 24 px stroke icon above an 11 px label (`--font-ui`, weight 500, sentence case, not uppercase).
   Icons are inline SVGs with `viewBox="0 0 24 24"`, `stroke="currentColor"`, `stroke-width="1.75"`, round caps
   and joins, and `aria-hidden="true"`:
   - Dashboard: four rects, `x/y` 3.5 and 13.5, each 7×7 with `rx="1"`.
   - Watchlist (eye): `M2.5 12s3.5-6.5 9.5-6.5 9.5 6.5 9.5 6.5-3.5 6.5-9.5 6.5S2.5 12 2.5 12z` plus a circle at
     12,12 with r 3.
   - Performance: `M3 17l6-6 4 4 8-8` and `M15 7h6v6`.
   - Dividends (coins): an ellipse at 12,6 with rx 7, ry 2.5, plus `M5 6v6c0 1.4 3.1 2.5 7 2.5s7-1.1 7-2.5V6` and
     `M5 12v6c0 1.4 3.1 2.5 7 2.5s7-1.1 7-2.5v-6`.
   - More: three filled circles, r 1.8, at x 5, 12 and 19, y 12.
4. Styling:
   - `position: fixed; inset: auto 0 0 0`.
   - `height: calc(var(--tabbar-h) + env(safe-area-inset-bottom))`, `padding-bottom: env(safe-area-inset-bottom)`.
   - Background `--header-bg`, `border-top: 1px solid var(--header-border)`, `z-index` above `.app-main`.
   - Inactive colour `--header-muted`. Active colour `--header-accent`, weight 600, with a top bar
     `box-shadow: inset 0 2px 0 var(--header-accent)`. Set `aria-current="page"` on the active cell (`NavLink`
     already does this for the links).
5. Make `.app-main`'s bottom padding `calc(var(--tabbar-h) + env(safe-area-inset-bottom) + var(--space-4))`, so the
   last content isn't hidden behind the bar. The viewport meta already has `viewport-fit=cover`.

## M2. Slim top bar

At ≤ 720 px the header is the 48 px bar plus the 28 px market strip, 76 px in total (it is ~150 px today).

1. Bar row: wordmark on the left, then on the right two 44×44 icon buttons:
   - **Health**: a `Link` to `/status`, using `useSourceHealth()` from PR 1. It shows a 22 px pulse-line icon
     (`M3 12h4l3-8 4 16 3-8h4`) and an 8 px dot at its top right: amber for `warning`, red for `error`, no dot
     for `ok`.
     `aria-label`: "Status: all sources OK" / "Status: N sources need attention".
   - **Account**: a button showing a 30 px circle with the user's initial. It opens the More sheet.
     `aria-label`: "Account and settings".
   Hide the desktop health pill and account menu at this width.
2. Market strip: 28 px tall, scrolling sideways as today. Make `.market-strip-row` `position: relative` and add an
   `::after` 56 px wide at the right edge, `pointer-events: none`, with a gradient from transparent to
   `--strip-bg`, so the strip reads as scrollable.
3. Remove the old phone rules in `shell.css` for the nav row: `.app-nav` `order: 3`, `flex-basis`, and the
   negative margins.

## M3. More sheet

1. Build it with a native `<dialog>` opened with `showModal()`. That gives a focus trap, Escape to close and
   inert background for free.
   - It is pinned to the bottom of the screen, full width, `--surface` background, `--border-strong` top border,
     and `--sheet-radius` on the top corners.
   - Bottom padding is `calc(var(--space-5) + env(safe-area-inset-bottom))`.
   - The backdrop is `rgba(0, 0, 0, 0.6)`. Clicking it closes the sheet.
   - It slides up in 180 ms, only under `prefers-reduced-motion: no-preference`.
   - It closes on route change.
2. Contents, top to bottom:
   - A 36×4 px grab handle (decorative).
   - User row: a 40 px initial circle, the username (`--fs-lg` 600), and the Trading 212 account names
     (`--fs-sm` muted) when configured.
   - **Status** (link to `/status`), with the health badge: dot plus "N need attention" in amber or red, or
     "All OK".
   - **Account and password** (link to `/account`).
   - **Projection settings** (link to `/account#projection`; add `id="projection"` to that panel), with the
     current low / expected / high returns as muted mono, e.g. `4 / 7 / 10%`, read from `useProjectionSettings()`.
   - **Theme**: the `ThemeToggle` at 40 px button height, sentence-case labels.
   - **Sign out**: a button in `--down` colour, still named "Sign out".
3. Rows are at least 56 px tall (64 px for the Theme row), with a 22 px stroke icon in `--text-muted`, the label at
   `--fs-lg`, a trailing 16 px chevron on links, and a bottom border on each row.

## M4. Dashboard: Holdings | Latest switch

1. Add a `?view=holdings|latest` search param (default `holdings`) to `DashboardPage`, so it survives reloads and
   the back button.
2. On phones only, render a tab switch above the panels:
   - `role="tablist"` with two `role="tab"` buttons, each with `aria-selected` and `aria-controls` pointing at the
     panel ids.
   - It is a 2-column grid on `--surface`, with a `--border-strong` border and 3 px padding. Each tab is 38 px
     tall, `--fs-lg`.
   - The selected tab has an `--accent` background, `--accent-text` text and weight 600.
   - "Holdings" shows the holdings count in mono `--fs-xs` after the label.
   - The switch is `position: sticky`, with `top` equal to the phone header height
     (`calc(var(--topbar-h-phone) + var(--strip-h-phone) + 1px)`) and `z-index` under the header.
3. Put `data-view` on `.dashboard`. In the phone media query, `.dashboard[data-view='holdings'] .panel-feed` and
   `.dashboard[data-view='latest'] .panel-holdings` are `display: none`. On desktop both panels always show, and
   the switch is hidden.
4. On the `latest` view on a phone:
   - Hide the news ticker (the feed already shows the same items).
   - Show a one-line summary above the switch: value in mono 18 px 600 on the left; today's change in `--up` /
     `--down` on the right, e.g. `+£129.94 · +0.36% today`.
   - Reuse `summarise()` from `lib/summary.ts`.
5. On phones, drop the panel's own "HOLDINGS" / "LATEST" title bar (visually hidden, still in the accessibility
   tree), because the switch names the view.

## M5. Holdings as compact rows on phones

The card layout in `dashboard.css` (the `@media (max-width: 720px)` block that turns `.holdings` table rows into
3-column cards) goes away.

1. Add `useMediaQuery(query)` (`useSyncExternalStore` over `matchMedia`) in `src/hooks/`. `HoldingsTable` renders
   a new `HoldingsList` instead of the table when `(max-width: 720px)` matches. Keep `TableFilters` above both.
2. `HoldingsList` markup:
   - One `<section>` per group. Each starts with a header row in mono `--fs-2xs`, uppercase muted, with a
     `--border-strong` bottom border, showing: `STOCKS · 5` on the left, then `TODAY` in a 64 px right-aligned
     column, then `VALUE / GAIN` in a 124 px right-aligned column.
   - Then a `<ul>` of rows. Each row is a `Link` to `/company/:symbol`, at least 60 px tall, with
     `padding: 8px 12px` (the 12 px is `--space-3`), `--surface` background and a `--border` bottom border, laid out
     in three parts:
     - **Left** (`flex: 1; min-width: 0`): the symbol in mono 14 px 600 `--link`; under it the name in `--fs-sm`
       muted on one line with ellipsis. US rows append ` · US$6,710.00` (the native value) to the name line.
     - **Middle** (64 px, right-aligned): today's % in mono `--fs-md`, with the change class.
     - **Right** (124 px, right-aligned): value (£) in mono 14 px; under it the gain as `+£132.72 · +4.4%` in
       `--fs-sm` with the change class. Shorten to whole pounds and whole percent when the full figure would pass
       15 characters (e.g. `+£4,534 · +181%`).
   - After each group, a subtotal line in the same three columns. After the last group, the Total line in bold.
   - Keep the existing note line (filtering count, partial totals, FX date) under the list.
3. The loading state is three skeleton rows in the same layout. The empty and no-match states are unchanged.
4. Test `HoldingsList`: render, group headers, the US$ suffix, links, and the subtotal and total.

## M6. One filter row on phones

1. `TableFilters` (holdings and watchlist):
   - The type options become pill chips: 36 px tall, `border-radius: 18px`, `--border-strong` border. The
     selected one has an `--accent` border and text on `--filing-bg`. Keep them as radio inputs inside labels, as
     today.
   - Then a 44×44 **Filter** icon button (three lines `M4 6h16M7 12h10M10 18h4`), labelled "Filter and search
     <noun>". It toggles a panel under the row (`useDisclosure()`) holding the market select, the status select
     on the watchlist, search, and Clear.
   - When market, status or search is set, the button shows a small `--accent` count badge.
   - Text inputs stay 16 px on touch screens (an existing rule, covered by `mobile.e2e.ts`).
2. `FeedList` on phones:
   - The row is `[Market ▾] [Companies ▾] [Filters (n)]`, controls 36 px tall.
   - The Filters panel holds the Type select, the three checkboxes and search. The count covers Type ≠
     "News and filings", any checked box, and search text.
   - On the Company page the row is `[Type ▾] [Filters]` plus a 44 px search icon button that opens the same panel
     with search focused.

## M7. Feed actions behind a ⋯ button on touch screens

Today, under `@media (hover: none)`, every news item shows Keep and Block <source> as full buttons.

1. Under `(hover: none)`, replace them with a 44×44 `⋯` button at the item's top right (`aria-label`:
   "Actions for <title>", `aria-haspopup="menu"`, `aria-expanded`). It opens a small menu with **Keep** / **Unkeep**
   and **Block <source>** (which still confirms first, as today).
   - The menu items keep the `action-keep` / `action-block` classes.
   - Use `matchMedia('(hover: none)')` through `useMediaQuery` to choose which to render. Don't render both.
2. A kept item shows a small **KEPT** tag in its meta row (mono `--fs-2xs`, `--kept` on `--kept-bg`), because the
   always-visible "Kept" button is gone.
3. The desktop hover behaviour is unchanged.
4. On phones, feed titles are `--fs-lg` (15 px is fine) and summaries are clamped to two lines
   (`-webkit-line-clamp: 2`).

## M8. Company page: tabs on phones

1. On phones the header is compact:
   - A 40 px logo or monogram, the name as `h1` at `--fs-xl`, and facts at `--fs-sm`.
   - Then the quote line: price in mono 28 px 600, change % in 15 px with its change class, and "as of" pushed to
     the right in `--fs-xs` muted.
2. When the company is held, a **Your position** strip shows four mono figures with uppercase labels in a 4-column
   grid: SHARES, AVG, VALUE, GAIN %.
   - Take them from the matching `usePortfolio()` holding.
   - Average price is `cost / shares` in `currency`, shown like the price: multiply by 100 and use pence when
     `priceCurrency` is GBX. Don't add API fields.
3. Tabs, a phone-only `?tab=news|trades|dividends|info` param (default `news`):
   - A full-width 4-column tablist, each tab 44 px tall, with a 2 px `--accent` underline on the selected one.
   - **News** shows the feed panel, **Trades** shows `CompanyTrades`, **Dividends** shows `CompanyDividends`.
   - **Info** shows the Reference panel, plus the "No LEI found" callout when it applies.
   - Hide the inactive panels with the same `data-tab` plus CSS approach as M4.
   - On desktop the two-column layout is unchanged.
4. The phone header on company pages shows a 44 px **Back** button (a chevron, `aria-label` "Back") in place of
   the wordmark, plus the symbol in mono 14 px 600. Back uses `navigate(-1)`, or goes to `/` when there's no
   history.

## M9. Wide tables on phones (Status, Dividends)

- Status (`.broker`, the providers table and the problems table) and the Dividends payments table must not be
  wider than the screen.
- Use the labelled-card pattern the holdings table used: hide `thead` visually, make each `tr` a grid with
  `data-label` captions. Add `data-label` to the cells first.
- Or, where a table only needs a scroll box, wrap it in `.table-scroll` with `overflow-x: auto` and a right-edge
  fade like the market strip.
- Prefer cards for the Trading 212 and providers tables (the state pill and Run now button must be reachable).
  A scroll box is fine for problems and payments.

## M10. Tests, docs, screenshots

- `e2e/mobile.e2e.ts`:
  - Add `/performance` to `ROUTES`. All routes must pass "fits the phone screen". Today every route fails because
    the nav overflows.
  - New test: the tab bar is visible, has five items, and each is at least 44×44.
  - New test: the top nav (`.app-nav`) is hidden.
  - New test: More opens a dialog that contains a "Sign out" button and closes on Escape.
  - New test: on `/`, the Latest tab shows `.feed-item`s and hides the holdings.
- Check for desktop regressions: the `app` project's e2e tests must still pass unchanged.
- `docs/design.md`: rewrite the "Phone (≤ 720 px)" convention bullet to cover the tab bar, top bar, More sheet,
  dashboard switch, holdings list, filter row, ⋯ actions and company tabs. Add the new tokens to the token table.
- Regenerate the phone screenshots in `docs/design/screens/` at 375 px, in both themes.

## PR 2 acceptance

At 390×844 (iPhone 15 viewport) with `?mock=reset`:

- No page is wider than the screen.
- Every tab bar item is ≥ 44 px, labels are 11 px sentence case, and the current tab is amber.
- The header is ≤ 80 px tall.
- Switching to Latest shows the first news item within the first screen.
- At least 4 holdings rows show above the tab bar on the Holdings view.
- Status, Account, theme and Sign out are reachable from More.
- No feed item shows Keep / Block buttons until ⋯ is tapped.
- At 1440 px nothing differs from PR 1.
- Lint, unit tests, build and e2e (all projects) pass. The PR description includes before and after phone
  screenshots.
