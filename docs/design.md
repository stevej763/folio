# Folio design

Folio is a personal share tracker: the shares I own and the ones I'm watching, with prices,
holdings and gains alongside the news and RNS announcements that move them. This document records the visual
design and the conventions new features should follow. Screenshots of every page, at 1440 px and 375 px, in
both themes, are generated into `design/screens/` (gitignored; see the README). The options this was chosen from, and the name
shortlist, are in [design/options/](design/options/).

## Direction: Terminal

Chosen from three options (Terminal, Broadsheet, Quiet) because the app is a trading and portfolio tool
first. It stays open all day on a desktop, and the job is scanning numbers and spotting what changed.

- **Dense and precise:** 13 px body text, 5 px table cell padding, and one-line feed summaries. Holdings and the feed sit side by side on
  wide screens, and the holdings panel stays in view (sticky) while the feed scrolls.
- **Numbers in mono:** every figure, symbol, time and label uses IBM Plex Mono with tabular figures, so
  columns line up and changes don't jitter as prices refresh. Prose (headlines, summaries, help text) uses IBM
  Plex Sans.
- **A dark header in both themes:** the bar and market strip are near-black with an amber rule. That
  anchors the page and keeps the market data readable in light mode too.
- **Amber marks filings:** RNS, Companies House and SEC items carry an amber badge and title. They are
  usually the most important items in the morning burst. Routine filings ("Transaction in Own Shares") are
  shown only on request, smaller and grey.
- **Calm enough to leave open:** no animation except the ticker (which stops under
  `prefers-reduced-motion`) and a slow pulse on the LIVE dot. Colour is reserved for gains, losses, filings
  and state.

## Files

| File | What's in it |
| --- | --- |
| `frontend/src/styles/tokens.css` | All design tokens: type, space, shape, and the light and dark palettes |
| `frontend/src/styles/fonts.css` | `@font-face` for the self-hosted fonts in `src/assets/fonts/` (SIL OFL licence alongside) |
| `frontend/src/styles/base.css` | Elements, controls, tables, shared utility classes and states |
| `frontend/src/styles/shell.css` | Header, nav, health pill, account menu, theme toggle, market strip, page frame, panels, splash |
| `frontend/src/styles/dashboard.css` | Ticker, portfolio summary, holdings, feed |
| `frontend/src/styles/pages.css` | Sign-in, account, watchlist, company, status, 404 |
| `frontend/src/lib/brand.ts` | The product name (`APP_NAME`) |
| `frontend/src/hooks/useTheme.ts` | Theme choice: System / Light / Dark |
| `frontend/src/hooks/useDisclosure.ts` | A button that opens a menu or popover: Escape and outside click close it |
| `frontend/src/lib/health.ts` | Each source's state, the list of things to fix (`attentionItems`) and the header's health pill |
| `frontend/src/hooks/useMediaQuery.ts` | Whether a media query matches (`PHONE`, `NO_HOVER`), for parts that render differently on phones |
| `frontend/src/components/TabBar.tsx`, `PhoneBarTools.tsx`, `PhoneBack.tsx`, `MoreSheet.tsx` | The phone shell: tab bar, top bar's health and account buttons, Back on company pages, the More sheet |
| `frontend/src/components/icons.tsx` | The phone navigation's stroke icons (24 × 24, `currentColor`) |

Plain CSS with custom properties: there is no framework or CSS-in-JS. Components keep their class names
(the tests and e2e suite rely on some of them: `.feed`, `.feed-item`, `.blocked-publishers li`).

## Tokens

Use tokens, never raw values, in component CSS. The main ones:

| Group | Tokens | Notes |
| --- | --- | --- |
| Type | `--font-ui` (Plex Sans), `--font-num` (Plex Mono); `--fs-2xs` 10.5 · `--fs-xs` 11 · `--fs-sm` 12 · `--fs-md` 13 (body) · `--fs-lg` 14 · `--fs-xl` 18 · `--fs-figure` 22 | `--label-tracking` for uppercase labels |
| Space | `--space-1`…`--space-7`: 4, 8, 12, 16, 24, 32, 48 | 4 px grid |
| Shape | `--radius` 2px, `--cell-y`/`--cell-x` table padding, `--control-h` 28px, `--bar-h`, `--header-h`, `--content-max` | Square, not rounded |
| Phone | `--topbar-h-phone` 48px, `--strip-h-phone` 28px, `--tabbar-h` 64px, `--touch` 44px (smallest tap target), `--sheet-radius` 10px | `--sheet-radius` rounds the More sheet's top corners: the one deliberate exception to the 2 px radius |
| Surfaces | `--bg`, `--surface`, `--surface-2` (zebra rows, panel title bars), `--border`, `--border-strong` | |
| Text | `--text`, `--text-muted`, `--link`, `--accent` (+ `--accent-text`), `--focus` | Accent: dark amber in light, amber in dark |
| Meaning | `--up`, `--down`; `--filing`/`--filing-bg`; `--kept`/`--kept-bg`; `--owned`/`--owned-bg`; `--warning-*`; source states `--ok`, `--bad`, `--paused`, `--off` (each with `-bg`) | |
| Header | `--header-bg`, `--header-text`, `--header-muted`, `--header-border`, `--header-up`, `--header-down`, `--header-accent`, `--strip-bg`; `--header-warning-bg`/`-border` and `--header-error-bg`/`-border` (health pill) | The same in both themes |

All text and status colours meet WCAG AA (4.5:1) against the surfaces they appear on, in both themes.

### Themes

`tokens.css` defines the light palette on `:root`. The dark palette overrides it in two places that must be
kept in step: `:root[data-theme='dark']` (chosen manually) and `@media (prefers-color-scheme: dark)` on
`:root:not([data-theme='light'])` (System). The toggle (`ThemeToggle`, on the Settings page under General; the
theme is set once, so it isn't in the header) stores `folio-theme` in localStorage. A small inline script in `index.html` applies it before first paint,
so there is no flash of the wrong theme, including on the sign-in screen.

## Conventions

- **Numbers:** add `.num` for tabular mono figures; in tables it also right-aligns (`th.num`, `td.num`). A
  missing value renders as `–` (from `lib/format.ts`).
- **Gains and losses** use `.up`, `.down` or `.flat` (`changeClass()`) and always carry a sign. Percentages
  get `+` from `formatPercent`. Use `signed()` from `lib/summary.ts` for money (`+£12.40`, `−£3.10`). Never
  show a gain or loss by colour alone.
- **Header:** wordmark, the main nav, then on the right a health pill and the account menu. The pill
  (`HealthPill`, `.health-pill[data-level]`) links to Status: "All running" with a green dot when nothing needs
  fixing, "N to fix" in amber when there are only warnings (AI out of credit, a skipped snapshot, a bank holiday
  sync that failed) and in red when there is an error (a source, the broker or an email failing) or the status can't
  be loaded; grey "Status" while loading. Rate limits never count: they clear on their own, so Status shows them
  in grey and the pill stays green. The count comes from `attentionItems()` in `lib/health.ts`, which the Status
  page's To fix list and the More sheet read too. The account menu is one button (initial, username, chevron;
  named "Account menu") opening Settings and Sign out. Menus and popovers use `useDisclosure()`: `aria-expanded` and
  `aria-controls` on the button, Escape (focus back to the button) and an outside click close them.
- **Settings and Status:** *Settings is what you choose; Status is what the app is doing.* Settings
  (`/settings`; `/account` redirects, keeping the hash, because sent emails link to it) holds every form and
  switch in five sections (General, Portfolio, Emails, News & filings, Account) with a section nav (chips on
  phones). It shows no errors or delivery results: a section with a health state shows a `.panel-chip` linking to its
  card on Status (Emails to `/status#emails`, News & filings to `/status#ai`). Status (`/status`) holds every health
  state, last run, queue and count, plus the actions that fix problems (Run now, Sync now, Sync bank holidays), and
  no forms. It is a To fix list (`#to-fix`) then the cards Broker sync (`#broker`), Emails (`#emails`), Sources
  (`#sources`), AI (`#ai`) and Background jobs (`#jobs`), each with a link back to its Settings section. The cards
  live in `components/status/`.
- **Prices:** London in pence (`115.50p`), values in pounds. Holdings have one value column, Value (£); US
  rows add the dollar value as a muted second line (`.value-native`), e.g. `£5,178.27` over `US$6,710.00`.
- **Weight:** each holding's share of the whole portfolio, to one decimal place, after a 32 × 4 px bar (`--link`
  on `--border`, filled to an inline `--w`). It is always against the whole portfolio, so filtering doesn't change
  a holding's weight; subtotals show their group's share and the total row the share shown (100.0% unfiltered).
  Company names are shown in full and wrap.
- **Labels:** column heads, figure captions and panel titles are small, uppercase and mono. Use
  `.label` for one-offs.
- **Panels:** `<section className="panel">` with an `<h2 className="panel-title">` title bar. A title bar that
  also holds controls is a `<div className="panel-title">` with the `<h2>` and a `.panel-meta` inside (a button
  can't go in a heading); the Holdings title bar holds the Trading 212 sync status and Sync now this way.
  Pages start with `<header className="page-header"><h1>`…. Status is an operations page: same parts, but
  plainer (title bars without fill).
- **Badges:** `.source-badge` / `.ticker-source` (filing source), `.status-badge.owned` / `.watching`,
  `.state-pill[data-state]` (ok, errors, paused, limited, off, waiting) with dot, colour and text. `paused` is
  amber (the AI out of credit); `limited` is grey like `off` (a rate-limited source).
- **Feed:** one row of controls: Market, Companies and Type selects (each as wide as its chosen option), a
  Filters button, then search taking the rest. Filters opens a popover with Show routine filings, Show off-topic news,
  Weaker matches and Kept only; when any is on, the button takes the accent outline and a count. Items are grouped by London
  day under a `.feed-day` heading row ("Today · Mon 14 Dec", "Yesterday · Sun 13 Dec", then "Fri 12 Dec"), so
  each item shows only its time (`HH:mm`, the full date and time in its `title`). The heading rows are not
  `.feed-item`s.
- **Quiet actions:** feed actions (Keep, Block) are hidden until the row is hovered or focused on devices
  that can hover, and a kept article's "Kept" stays visible. Touch screens get them from a ⋯ menu instead, with
  a KEPT tag on kept articles.
- **States:** `.state` plus `.state-loading` (gentle pulse), `.state-empty` or `.state-error` for
  in-panel messages; `.callout` for a notice that matters but isn't an error (e.g. no LEI). Errors that
  block an action use `role="alert"`; confirmations use `role="status"`.
- **Forms:** wrap the input in a `<label className="field">`, or give it an `aria-label` in tables. Never
  rely on a placeholder alone. The primary action uses `.button-primary`; destructive actions use
  `.button-danger` (red on hover) and still ask first.
- **Focus:** everything focusable shows a 2px amber outline (`:focus-visible`).
- **Phone (≤ 720 px):** the layout is rebuilt for a thumb, not squeezed. Desktop is untouched: phone styles
  live in `@media (max-width: 720px)`, and phone-only elements are hidden above it.
  - **Tab bar** (`TabBar`, `.tab-bar`): fixed to the bottom, `--tabbar-h` plus the home-bar inset, on
    `--header-bg`. Dashboard, Watchlist, Performance, Dividends and More, each a 24 px stroke icon over an 11 px
    sentence-case label; the current one is amber with a 2 px bar along its top and `aria-current="page"`. More
    counts as current on Status, Settings and company pages. The header nav (`.app-nav`) is hidden.
  - **Top bar**: 48 px over the 28 px market strip (78 px in all), the strip fading at its right edge to show
    it scrolls. Wordmark on the left; on the right a 44 px health button (pulse icon, amber or red dot when a
    source needs attention, linking to Status) and a 44 px account button (the initial) that opens More. On a
    company page, Back and the symbol replace the wordmark. The health pill and account menu are hidden.
  - **More sheet** (`MoreSheet`): a modal `<dialog>` pinned to the bottom, `--sheet-radius` top corners, over a
    60% black backdrop; Escape, a tap on the backdrop or a route change closes it. The user and Trading 212
    accounts, then 56 px rows: Status (with "N to fix" or "All running"), Settings, Theme (the toggle) and Sign
    out in `--down`.
  - **Dashboard**: a sticky Holdings | Latest switch (`?view=`) shows one panel at a time; the panel titles
    are only read out. Latest hides the ticker and shows the value and today's move in one line.
  - **Holdings** are a list (`HoldingsList`), not a table: about 60 px a row, symbol and name (US rows add
    the dollar value), today's move, value over gain (`compactGain`: whole pounds and percent when the full
    figure won't fit), with group subtotals and the total.
  - **Filters**: one row. Holdings and watchlist: the type as pill chips, then a 44 px Filter button (with a
    count) opening market, status, search and Clear. Feed: Market, Companies and Filters, with Type, the
    options and search in the panel; on a company page, Type, Filters and a search button.
  - **Feed actions**: on touch screens (`hover: none`) Keep and Block sit behind a 44 px ⋯ menu, and a kept
    item shows a KEPT tag. Phone titles are 14 px with two-line summaries.
  - **Company page**: a compact header (40 px logo, 28 px price), a Your position strip when held (shares,
    average price, value, gain %), and News | Trades | Dividends | Info tabs (`?tab=`).
  - **Wide tables**: Trading 212 accounts and sources become labelled cards (`data-label`); problems and
    dividend payments scroll sideways in `.table-scroll` with a fade at the edge. The watchlist is a card per
    company.
  - Tap targets are at least 44 px (`--touch`); text fields are 16 px on touch screens so iOS doesn't zoom.
- **Times:** always Europe/London via `formatLondonTime` / `timeAgo` (and `londonDayKey`, `formatLondonDay`,
  `formatLondonClock` for the feed's day groups), with `en-GB` formatting throughout.

## Working on the design

`npm run dev:mock` in `frontend/` runs the app with mock data and no backend. The README lists the
scenarios (signed out, first run, empty, error, partial totals, slow, stream down).
`npm run screenshots` generates the screenshots in `docs/design/screens/` (gitignored)
(`frontend/scripts/screenshots.mjs`, which starts the mock app itself); `--changed` shoots only the pages
a branch touches, and `docs/design/screens/index.html` shows them all in one page. See the README's
Screenshots section.
