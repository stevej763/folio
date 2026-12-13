# Design brief: News Tracker frontend

You are taking on the visual design of a working React app. The features are built and tested; the styling is a placeholder (`frontend/src/index.css` says so). Your job is the look and feel: layout, typography, colour, spacing, components and states. Do not change what the app does.

## The product

A personal dashboard for one UK-based private investor. It tracks news and regulatory announcements for companies they own or are watching. Most holdings are London-listed (FTSE 100, FTSE 250, AIM); some are US. It runs online behind a single-user login, so there's no marketing, onboarding or multi-user UI.

How it gets used:
- **The morning check.** RNS announcements land at 07:00 London time, so there's a burst of results, trading updates and director dealings first thing. The user wants to see quickly what's new for their companies and whether any of it matters. Expect this on a phone as often as on a laptop.
- **Glancing during the day.** The dashboard stays open in a tab. Prices refresh every minute and new items arrive live over SSE, so it needs to be calm enough to sit open all day without being distracting.
- **Occasional upkeep.** The user adds companies, records shares and the average price paid, and edits notes.

The user is financially literate. Favour information density, scannability and precision over friendliness. Think of the best parts of a broadsheet's markets page and a trading terminal, without being a Bloomberg pastiche. Pick a clear, deliberate direction and commit to it; don't fall back on a generic SaaS dashboard look.

## Stack and constraints

- Vite 8, React 19, TypeScript, React Router 8, TanStack Query 5. Styles are a single plain CSS file, `frontend/src/index.css`, imported in `main.tsx`.
- **Styling approach:** plain CSS with custom properties (design tokens) is preferred. You may split it into several files or use CSS modules. Don't add a CSS framework or component library without a strong reason; if you add a dependency, say why. Self-hosted fonts are fine. Avoid CDNs, because the app is served by Spring Boot from the same origin.
- **Don't touch:** `src/api/*`, `src/hooks/*`, `src/lib/*` and anything under `backend/`. Data fetching, formatting (`lib/format.ts`) and the ticker merge logic are tested and correct.
- **You may change** the JSX markup in `src/components/*`, `src/pages/*` and `App.tsx` to restructure layout, add wrapper elements and class names, or swap native controls for better ones, as long as the behaviour stays the same.
- **Tests must still pass:** `cd frontend && npm test`, `npm run lint` and `npm run build`. Tests check these, so keep them:
  - the formatted values `115.50p`, `US$1,693.25`, `£1,306.82` and `£2,461.82`, and the text "ECB exchange rates from …" in the holdings table
  - in the news ticker: headline links with `target="_blank"` and `rel="noopener noreferrer"`; an `RNS` source label; an element titled "Live updates on"; the text "No recent news" when it's empty; and the duplicated copy of the list marked `aria-hidden`
- **Accessibility:** WCAG AA contrast, visible focus states, and keyboard-usable controls. Gains and losses must not be shown by colour alone (the signs `+` and `−` already help; keep them). Respect `prefers-reduced-motion`; the ticker already stops scrolling under it.
- **Locale:** British English and `en-GB` formatting throughout. All times show in Europe/London time.

## Running it

See `README.md`. The quickest route with real data:

```sh
docker compose -f compose.dev.yaml up -d postgres
cd backend && ./gradlew bootRun        # needs JAVA_HOME=/opt/homebrew/opt/openjdk@25
cd frontend && npm install && npm run dev   # http://localhost:5173
```

Then add `VOD.L`, `LLOY.L`, `BT-A.L` and `AAPL` on the Watchlist page (mark two as owned, with shares and a price) and trigger ingestion with `POST /api/admin/ingest/run` to fill the feed. If you can't run the backend, mock the API locally with fixtures shaped like `src/api/types.ts` (see `src/test/fixtures.ts` and `HoldingsTable.test.tsx`), but don't commit the mocks or wire them into the app.

Check every screen at about 375px, 768px and 1440px wide, in light and dark mode.

## Screens and components

**App shell (`App.tsx`)**
- The header holds the nav (Dashboard, Watchlist), `MarketStrip` and `BackendStatus`.
- `BackendStatus` is a developer leftover ("Backend: UP"). Reduce it to a small, quiet indicator that only draws attention when the backend is unreachable.
- A login screen comes in a later phase. Leave room for a sign-out control in the header.

**MarketStrip:** FTSE 100, FTSE 250, GBP/USD (4 decimal places) and S&P 500, each with its level and day change %, plus an "LSE open / closed" badge (weekdays 08:00–16:30 London time). It's always visible, so keep it compact, and make it work on a phone (scrolling sideways or condensing is fine).

**NewsTicker (dashboard top):**
- A continuously scrolling strip of up to 30 recent items. Each item shows the symbol(s), an `RNS`/source label for filings, the headline as a link, and its age ("5m", "3h").
- Hovering pauses it, and a "● LIVE" indicator shows the SSE connection state.
- Filings (`kind: FILING`) should read as distinct from news; RNS announcements are often the most important items.
- Decide whether a scrolling ticker is the right pattern on mobile. A stacked "latest" list is an acceptable alternative at small sizes, if it uses the same data and keeps the tested markup.

**HoldingsTable (dashboard):**
- Columns: Company, Shares, Price, Today, Value (own currency), Value (£), Gain (£), Gain %, with a totals row in £ and a footnote about partial totals and the ECB rate date.
- London prices are in **pence** (`115.50p`); values are in pounds. US rows show both US$ and £.
- Right-align numbers and use tabular figures.
- Make the GBP total and the day's movement the headline figures; consider a summary above the table (total value, total gain, today's change).
- On mobile, an 8-column table won't fit; design a card or priority-column layout.

**FeedList (dashboard "Latest" and the company page):**
- A filterable, paged list. Filters: market, owned/watching, type (news/filings), "show routine filings", "weaker matches" and a text search. They're plain `<select>`s and checkboxes today; segmented controls or chips would suit them better.
- Each row has the London time, symbol links, the source (for filings, "RNS · Final Results"), the headline linking out in a new tab, and an optional summary (up to 280 characters).
- `noisy` filings (buybacks, total voting rights and similar) appear only when the routine-filings filter is on, and should look clearly de-emphasised.
- `category` is in the data but not shown yet; you may show it as a badge.
- Design the empty, loading and error states and the "Load more" button.

**WatchlistPage:**
- `AddCompanyForm`: a search box with debounced results (symbol, name, London/US), then a small form: Watching or "I own this"; if owned, shares, average price and currency (pence or pounds for London, US$ or £ for US).
- `WatchlistTable`: rows switch into inline editing (status, shares, price and currency, notes) with Save/Cancel; Remove uses `confirm()` today, which you may replace with an inline confirmation.
- Make the difference between owned and watching easy to see.

**CompanyPage (`/company/:symbol`):**
- Header: logo (often missing for UK companies, so design a fallback such as a monogram), name, symbol, exchange, market and industry, price and day change, and "as of" time.
- An identifiers list (LEI, Companies House number and SEC CIK, each linking out) and the names used to match headlines. It's reference detail, so keep it secondary. Note the warning shown when a UK company has no LEI: without one, RNS announcements can't be fetched. It should be noticeable but not alarming.
- Then the company's feed.
- There is no price history API, so don't design a chart that needs one.

**Shared:** up/down/flat colour classes (`.up`, `.down`, `.flat` from `changeClass`), `.muted`, `.error`, buttons, inputs, selects, tables, badges, links and focus rings. A missing value renders as `–`.

## Deliverables

1. A token layer (colour, type scale, spacing, radius, borders and motion) as CSS custom properties, with light and dark themes following `prefers-color-scheme`.
2. Restyled versions of every screen and component above, including loading, empty, error, live and disconnected states.
3. A responsive layout that works from phone to wide desktop. On wide screens, consider putting holdings and the feed side by side.
4. A favicon that matches the new look (`frontend/public/favicon.svg`).
5. A short `docs/design.md` covering the direction you chose and why, the tokens, and the component conventions, so future features can follow them.
6. Screenshots of the dashboard, watchlist and company page at mobile and desktop sizes, in both themes.

Work on the current branch, `feature/watchlist-and-ingestion`, or a branch off it. Don't commit or push until asked. Before you start building, reply with your chosen direction (type, palette, density and one or two reference points) in a few lines, so it can be confirmed first.
