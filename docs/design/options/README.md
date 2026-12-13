# Visual direction options

> **Decision (13 Dec 2026):** Terminal, named **Folio**. See [../design.md](../design.md). The three-direction
> stylesheet these screenshots came from was replaced by the single Terminal token layer, so they can't be
> re-rendered from the current code; the commit "Add design token layer and three visual direction options"
> has it.

Every screenshot is the real app in mock mode (`npm run dev:mock`), rendered at 1440×900 (dashboard and
login) and 375 px wide (phone, 2× scale), in Chromium. All three directions use the same components and
markup. They differ only in design tokens (`frontend/src/styles/tokens.css`) and a few layout rules
(`frontend/src/styles/directions.css`), keyed on `html[data-direction]`. Dark mode follows the system
setting. The theme toggle is stage 3. All text and status colours were checked for WCAG AA contrast (4.5:1)
in both themes.

The data is the mock data: a Sunday evening, so the RNS burst is Friday 07:00.

Shared across all three:

- **Two-tier header:** wordmark, nav and account on top; a slim market strip (LSE badge, FTSE 100/250,
  GBP/USD, S&P 500) under it. Status is pushed right, as a quieter utility link.
- **Headline figures above the holdings:** total value, today's move in £ and %, and total gain. Gains
  carry an explicit `+`/`−` as well as colour.
- **Holdings stay in view:** on wide screens the holdings panel is sticky beside the scrolling feed. On a
  phone each holding becomes a card.
- **Filings look different from news:** each filing has a source badge (RNS, Companies House, SEC).
  Keep/Block appear on hover or focus, and kept articles keep a visible "Kept" marker. On touch, the
  actions are always shown.

## A. Terminal (wordmark: Tape)

| Light | Dark |
|---|---|
| ![](terminal-dashboard-light.png) | ![](terminal-dashboard-dark.png) |

Phone: [terminal-dashboard-phone.png](terminal-dashboard-phone.png) · Login: [terminal-login-light.png](terminal-login-light.png)

- **Type:** IBM Plex Mono for every number, label and symbol; IBM Plex Sans for headlines.
  Uppercase, letter-spaced labels. 13 px base.
- **Palette:** near-black header and strip in both themes, with an amber accent for RNS and filings.
  Dark mode is the natural home.
- **Density:** the highest. 5 px cell padding, zebra rows, one-line summaries, about 14 feed items above
  the fold.
- **Good at:** scanning numbers all day, and the morning RNS burst (amber filings stand out). It also
  feels like a trading tool.
- **Weak at:** long headlines and summaries are cramped, and uppercase mono labels are harder to read on
  a phone. Some may find it busy to leave open all day.

## B. Broadsheet (wordmark: Paternoster)

| Light | Dark |
|---|---|
| ![](broadsheet-dashboard-light.png) | ![](broadsheet-dashboard-dark.png) |

Phone: [broadsheet-dashboard-phone.png](broadsheet-dashboard-phone.png) · Login: [broadsheet-login-light.png](broadsheet-login-light.png)

- **Type:** Source Serif 4 for the wordmark, headline figures and headlines; Inter for the UI and tables.
- **Palette:** warm paper and ink, an oxblood accent for section kickers and RNS, and double rules. Dark
  mode is warm charcoal.
- **Layout:** holdings full width at the top; the feed below as a "wire", with London time and symbol in a
  left gutter. No boxes, only rules.
- **Good at:** reading the news well, calm enough to leave open, with a distinctive London character. The
  holdings table has room for every column at full width.
- **Weak at:** using a wide monitor for two things at once, because holdings and feed are stacked, so you
  scroll past the holdings to reach the feed. It is the least dense of the three, and the serif look is
  closest to a news site.

## C. Quiet (wordmark: Holdfast)

| Light | Dark |
|---|---|
| ![](quiet-dashboard-light.png) | ![](quiet-dashboard-dark.png) |

Phone: [quiet-dashboard-phone.png](quiet-dashboard-phone.png) · Login: [quiet-login-light.png](quiet-login-light.png)

- **Type:** Inter throughout, with tabular figures. Sentence-case labels.
- **Palette:** cool neutral greys, a single blue accent, and purple for filing badges. Panels are soft
  white cards (dark: slate).
- **Layout:** holdings (60%) and feed (40%) side by side in cards. Company names sit under the symbol to
  leave room for all eight columns.
- **Good at:** being calm and legible all day, the most neutral and easiest to extend, and readable on a
  phone.
- **Weak at:** having the least character. It is the closest to the generic dashboard look the brief
  warns against, and filings are less prominent than in Terminal.

## Mixing

Mixes work well because the directions share components. Some likely combinations:

- **Terminal density with Quiet's type:** Inter, sentence case, side by side, tighter rows.
- **Broadsheet styling in a side-by-side layout:** serif headlines and paper palette, with the holdings
  beside the feed.
