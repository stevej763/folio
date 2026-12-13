# Design brief: share tracker frontend (working name "News Tracker")

You are taking on the visual design of a working React app. The features are built and tested; the styling is a placeholder (`frontend/src/index.css` says so). Your job is the look and feel: layout, typography, colour, spacing, components and states. Do not change what the app does.

Work in three stages, and stop for approval after the second:

1. **Mock-data mode** (see below), so you can see every screen without the backend.
2. **Name and direction options:** recommend new names for the app, render 3 distinct visual directions, and **stop**. Wait for the owner to pick a name and a direction (or ask for a mix) before building further.
3. **Build** the chosen direction across the whole app.

## The product

A personal **share tracker** for one UK-based private investor: the shares they own and the shares they're interested in. It is not a news site. News and regulatory announcements are one part of it, alongside:
- live prices
- holdings, value and gain in pounds
- day moves
- market context

Design it as a trading and portfolio tool first. Shares and money are the main subject; the news is there because it moves them.

Most holdings are London-listed (FTSE 100, FTSE 250, AIM); some are US. It runs on the owner's home server, reachable only on their LAN, behind a single-user login. There's no marketing, onboarding or multi-user UI.

How it gets used:
- **Mostly on desktop.** The dashboard stays open in a browser tab on a laptop or monitor through the day. Prices refresh every minute and new items arrive live over SSE, so it needs to be calm enough to leave open all day without being distracting. **Design desktop first**, and use wide screens well.
- **The morning check.** RNS announcements land at 07:00 London time, so there's a burst of results, trading updates and director dealings first thing. The user wants to see quickly what's new for their companies and whether any of it matters. Sometimes this happens on a phone: the phone layout must work well, but it's secondary.
- **Occasional upkeep.** The user adds companies, records shares and the average price paid, and edits notes. They keep articles worth holding on to (articles are otherwise deleted after 6 months), block low-quality publishers, and now and then check the Status page to see whether the news and filings sources are healthy.

The user is financially literate. Favour information density, scannability and precision over friendliness. Avoid a generic SaaS dashboard look.

## Stack and constraints

- Vite 8, React 19, TypeScript, React Router 8, TanStack Query 5. Styles are a single plain CSS file, `frontend/src/index.css`, imported in `main.tsx`.
- **Styling approach:** plain CSS with custom properties (design tokens) is preferred. You may split it into several files or use CSS modules. Don't add a CSS framework or component library without a strong reason; if you add a dependency, say why. Self-host fonts: no CDNs, because Spring Boot serves the built app from the same origin on a LAN-only server.
- **Don't change the behaviour of** `src/api/*` (including `auth.ts` and `client.ts`), the existing files in `src/hooks/*` and `src/lib/*`, or anything under `backend/`. Data fetching, auth, CSRF handling, formatting (`lib/format.ts`) and the ticker merge logic are tested and correct. You may add new files, such as a theme hook.
- **You may change** the JSX markup in `src/components/*`, `src/pages/*` and `App.tsx` to restructure layout, add wrapper elements and class names, or swap native controls for better ones, as long as the behaviour stays the same.
- **Tests must still pass:** in `frontend/`, `npm test`, `npm run lint` and `npm run build` at the end of every stage. At the end of stage 3, also run the Playwright browser tests, `npm run e2e` (they need Docker; see the README). The unit tests look up elements by text, label and role, so keep these exactly:
  - **Holdings:** the formatted values `115.50p`, `US$1,693.25`, `£1,306.82` and `£2,461.82`, and the text "ECB exchange rates from …".
  - **News ticker:**
    - headline links with `target="_blank"` and `rel="noopener noreferrer"`
    - an `RNS` source label
    - an element titled "Live updates on"
    - the text "No recent news" when it's empty
    - the duplicated copy of the list marked `aria-hidden`
  - **Sign-in screens:**
    - input labels "Username", "Password", "Default password", "New password …" and "Repeat new password"
    - buttons named "Sign in", "Save password" and "Sign out"
    - the heading "Choose your password"
    - errors shown with `role="alert"`

    Labels must stay programmatically tied to their inputs: a wrapping `<label>` or `htmlFor`/`id`, not placeholder-only fields.
  - **Feed actions:** buttons named "Keep" (with `aria-pressed`; "Kept" once kept) and "Block {publisher}".

  The Playwright tests in `frontend/e2e/` run the real app in Chromium at desktop size. Beyond the above, they rely on:
  - **Class names:** `.feed`, `.feed-item` and `.blocked-publishers li`.
  - **Accessible names:** the ticker's `aria-label="Latest news"`; the filters "Show routine filings", "Kept only" and "Market" (a native `<select>`, chosen by its option label "London only"); the nav links "Dashboard" and "Status"; and the headings "Holdings" and "Stored data".
  - **Real table rows:** in the holdings, watchlist and status tables, picked with `getByRole('row')`. Watchlist rows have "Edit"/"Save" buttons and a number input.
  - **Native `confirm()` dialogs:** "Block {publisher}" is accepted through one.
  - **Exact text:** "Wrong username or password.", "Off (not configured)" and "No source is currently failing.".

  If a design change genuinely needs one of these to change, such as a segmented control replacing the market `<select>` or an inline confirmation replacing `confirm()`, update the e2e test in the same commit so it checks the same behaviour, and say so in your summary. Don't weaken what a test checks.
- **Accessibility:** WCAG AA contrast in both themes, visible focus states, and keyboard-usable controls. Gains and losses must not be shown by colour alone (the signs `+` and `−` already help; keep them). Respect `prefers-reduced-motion`; the ticker already stops scrolling under it.
- **Locale:** British English and `en-GB` formatting throughout. All times show in Europe/London time.

## Stage 1: mock-data mode (to be committed)

The real app needs the Java backend, Postgres, API keys and a sign-in, so build a dev-only mock mode first. It will be kept and reused for future design work.

- **Running it:** add a script such as `npm run dev:mock`. MSW (Mock Service Worker, a dev dependency) is the suggested tool. Mocks must never be part of the production build, of `npm run dev`, or of the image the e2e tests build. They must not affect the Vitest tests either (those stub `fetch` themselves).
- **Data:** put fixtures in one place (e.g. `src/mocks/`) and type them with `src/api/types.ts`. Cover every endpoint the app calls:
  - **Auth:** `GET /api/auth/me`, `POST /api/auth/login`, `/password` and `/logout`. Provide a way to start signed out, on the first-run "Choose your password" screen, or signed in; a query parameter or env var is fine.
  - **Data endpoints:**
    - `/api/watchlist` (GET/POST/PUT/DELETE)
    - `/api/companies/search` and `/api/companies/{symbol}`
    - `/api/quotes`, `/api/portfolio` and `/api/market/indices`
    - `/api/feed`, including cursor paging and the query-string filters (`keptOnly` among them)
    - `PUT`/`DELETE /api/articles/{id}/keep`
  - **Status page endpoints:** `/api/admin/ingest/status`, `POST /api/admin/ingest/run`, `/api/admin/storage` and `/api/admin/blocked-publishers` (GET/POST/DELETE). Blocking a publisher should hide its articles from the mocked feed.
  - **`/api/feed/stream` (SSE):** send a `ready` event, then an `item` event every 10–20 seconds, so the live ticker can be seen working.
- **Realistic content:**
  - UK companies (e.g. `VOD.L`, `LLOY.L`, `BT-A.L`, `RR.L`, `AZN.L`) and a couple of US ones (`AAPL`, `MSFT`)
  - a mix of owned and watching, priced in pence and in dollars
  - a 07:00 RNS burst: results, trading update, director dealing
  - noisy filings: "Transaction in Own Shares", "Total Voting Rights"
  - Companies House and SEC filings
  - long and short headlines, with and without summaries
  - a UK company with no LEI and one with no logo
  - some kept articles, and a couple of blocked publishers
  - for the Status page: sources in every state (OK, Errors, Paused (rate limited), Off (not configured), Waiting for first run), with a few per-company errors
- **States:** make the empty, loading (artificial delay), error and partial-totals (`complete: false`) states easy to reach.
- **README:** document it in a short section.

The real stack still works if you want to check against it: see `README.md` (you need `APP_USERNAME` and `APP_DEFAULT_PASSWORD` in `.env`; the first sign-in leads to the set-password screen).

## Stage 2: name and direction options

### Name

"News Tracker" undersells the app, and the owner wants a better name. Recommend **5–8 names** that fit a personal tracker for shares owned and watched, with a UK/London-market flavour where it helps.

For each name:
- one line on why it fits
- the tone it sets (e.g. terminal-like, editorial, understated)
- which visual direction below it suits best
- any obvious clash with a well-known finance product or brand; flag these rather than dropping them silently

Put your top pick first. Use your favourite names as the wordmark in the direction screenshots, but don't rename anything in the code until the owner chooses.

Once a name is chosen, apply it everywhere a user sees it:
- the `<title>` in `index.html`
- the wordmark in the header
- the login and first-run screens
- the favicon
- `docs/design.md`

Leave code identifiers alone: the `app.newstracker` Java package, the Docker/compose service names, database names and the repo folder stay as they are. Mention anything else you think should be renamed later, but don't do it.

### Visual directions

Produce **3 clearly different visual directions**. For example, one dense and terminal-like, one editorial/broadsheet, and one cleaner and more minimal; use your own judgement on the exact spread.

**For each direction:**
- Show it with **real screenshots of the dashboard rendered by the app** under mock mode, not hand-drawn mockups. Use a swappable token set or theme class per direction so you don't fork the components.
- Include a desktop dashboard at about 1440px in light and dark, plus one phone-width (375px) dashboard and the login screen.
- Add a short note: the typefaces, the palette, how dense it is, and what it's good and bad at for this use.

Save the screenshots under `docs/design/options/`, and the name recommendations as `docs/design/options/names.md`. Then stop and ask which name and which direction to take forward.

## Stage 3: screens and components

**App shell (`App.tsx`, wrapped in `AuthGate`)**
- **Header:** the nav (Dashboard, Watchlist, Status), `MarketStrip`, and `UserMenu` (the username links to `/account`, plus a "Sign out" button). The theme toggle goes here too. That's a lot for one bar, so give the wordmark, nav, market data and account controls a clear order. Status is a utility page, not a main destination: it can be visually quieter than Dashboard and Watchlist, but keep its link named "Status".
- **`AuthGate` states:**
  - While it checks the session it renders nothing (`null`). Consider a minimal splash instead, so there's no blank flash.
  - When the server can't be reached it shows plain text ("Can't reach the server…"); give it a proper full-page error state.
- **404:** the not-found route is a bare paragraph; style it.

**Sign-in screens (`LoginPage`, and the first-run screen inside `AuthGate`)**
- The login form has a username and password, a "Signing in…" pending state, and errors (wrong credentials; "Too many failed attempts…" after rate limiting).
- The first-run "Choose your password" screen has an explanatory paragraph and `ChangePasswordForm` with the label "Default password". It needs a minimum of 10 characters, warns when the two new passwords don't match, and shows pending and error states.
- These are the first thing seen on every new session, so give them a considered, branded but restrained look: the product name/wordmark, centred card or split layout. Both themes apply.

**Account page (`/account`):** "Signed in as …" and the change-password form, with a success message (`role="status"`). The theme preference could also live here.

**MarketStrip:**
- FTSE 100, FTSE 250, GBP/USD (4 decimal places) and S&P 500, each with its level and day change %.
- An "LSE open / closed" badge (weekdays 08:00–16:30 London time).
- It's always visible, so keep it compact. On a phone, scrolling sideways or condensing is fine.

**NewsTicker (dashboard top)**
- A continuously scrolling strip of up to 30 recent items. Each item shows the symbol(s), an `RNS`/source label for filings, the headline as a link, and its age ("5m", "3h").
- Hovering pauses it, and a "● LIVE" indicator shows the SSE connection state; design the disconnected state too.
- Filings (`kind: FILING`) should read as distinct from news; RNS announcements are often the most important items.
- On a phone, a stacked "latest" list is an acceptable alternative, if it uses the same data and keeps the tested markup.

**HoldingsTable (dashboard)**
- Columns: Company, Shares, Price, Today, Value (own currency), Value (£), Gain (£), Gain %.
- A totals row in £, and a footnote about partial totals and the ECB rate date.
- London prices are in **pence** (`115.50p`); values are in pounds. US rows show both US$ and £.
- Right-align numbers and use tabular figures.
- Make the GBP total and the day's movement the headline figures; consider a summary above the table (total value, total gain, today's change).
- On a phone, switch to a card or priority-column layout.

**FeedList (dashboard "Latest" and the company page)**
- A filterable, paged list. Filters: market, owned/watching, type (news/filings), "Show routine filings", "Weaker matches", "Kept only" and a text search. They're plain `<select>`s and checkboxes today. Segmented controls or chips would suit them better (see the e2e note above if you change the market `<select>`).
- Each row has the London time, symbol links, the source (for filings, "RNS · Final Results"), the headline linking out in a new tab, and an optional summary (up to 280 characters).
- News rows also have two actions: **Keep/Kept** (a toggle; kept articles survive the 6-month clean-up) and **Block {publisher}** (asks first, then hides everything from that publisher). They're secondary to reading, so make them quiet until hover or focus on desktop, but always reachable by keyboard and on touch. A kept article should be recognisable in the list.
- `noisy` filings appear only when "show routine filings" is on, and should look clearly de-emphasised.
- `category` is in the data but not shown yet; you may show it as a badge.
- Design the empty, loading and error states and the "Load more" button.
- On wide screens, consider putting the holdings and the feed side by side.

**WatchlistPage**
- `AddCompanyForm`: a search box with debounced results (symbol, name, London/US), then a small form: Watching or "I own this"; if owned, shares, average price and currency (pence or pounds for London, US$ or £ for US).
- `WatchlistTable`: rows switch into inline editing (status, shares, price and currency, notes) with Save/Cancel. Remove uses `confirm()` today, which you may replace with an inline confirmation.
- Make the difference between owned and watching easy to see.

**CompanyPage (`/company/:symbol`)**
- **Header:** the logo, name, symbol, exchange, market and industry, then price, day change and "as of" time. Logos are often missing for UK companies, so design a fallback such as a monogram.
- **Identifiers:** LEI, Companies House number and SEC CIK (each linking out), plus the names used to match headlines. This is reference detail, so keep it secondary.
- **No-LEI warning:** when a UK company has no LEI, a warning says RNS can't be fetched. It should be noticeable but not alarming.
- **Feed:** the company's news and announcements follow.
- There is no price history API, so don't design a chart that needs one.

**StatusPage (`/status`)**

An operations page: it should look like part of the same app, but plainer. It has four sections:
- **Sources:** a wide 12-column table, with a row for each source (yahoo-rss, google-news, uk-feeds, fca-rns, sec, companies-house, marketaux, guardian, finnhub). Each row shows:
  - the type and state: OK / Errors / Paused until … (rate limited) / Off (not configured) / Waiting for first run
  - when it last ran, and the counts from that run: companies, fetched, new, duplicates, not relevant, blocked, failed
  - a "Run now" button

  Make the state scannable: a status dot or pill and colour, plus the text. Rows already carry `data-state`. Consider grouping the count columns or making them less prominent.
- **Problems:** a table of per-company errors, or "No source is currently failing.".
- **Stored data:** a definition list of article/filing counts, the oldest article, the clean-up policy and the last run, and the number of articles hidden by the blocklist.
- **Blocked publishers:** a list with "Unblock" buttons, plus a small form to add one.

On a phone, the sources table can scroll sideways or collapse to cards.

**Shared:**
- the up/down/flat classes (`.up`, `.down`, `.flat` from `changeClass`), `.muted` and `.error`
- buttons (including the disabled/pending state), inputs, selects, tables, badges, links and focus rings
- a missing value renders as `–`

## Themes

- Build light and dark themes from one token layer, using CSS custom properties.
- The default follows `prefers-color-scheme`, and a manual toggle (System / Light / Dark) in the header overrides it.
- Store the choice in `localStorage`, and apply it before the first paint (a small inline script in `index.html`) so there's no flash of the wrong theme. That includes the login screen.

## Deliverables

1. The mock-data mode (stage 1).
2. Name recommendations, plus direction screenshots and notes, in `docs/design/options/` (stage 2), then a pause for a decision.
3. For the chosen direction:
   - the token layer
   - both themes and the toggle
   - restyled versions of every screen and component above, including the loading, empty, error, live/disconnected and pending states
   - a layout that is designed desktop first and works down to a phone
4. The chosen name applied in the UI (see stage 2), and a favicon that matches the new look and name (`frontend/public/favicon.svg`).
5. A short `docs/design.md` covering the chosen direction and why, the tokens, and the component conventions, so future features can follow them.
6. Final screenshots of the login, dashboard, watchlist, company, status and account pages, at 1440px and 375px wide, in both themes.

Create a new branch off `main` (e.g. `feature/design`) and work there; never commit to `main`. Commit in logical steps (mock mode, options, final design), but don't push or open a pull request until asked.
