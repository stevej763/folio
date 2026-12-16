# Email redesign: Terminal style

The daily, weekly, monthly and yearly emails get Folio's Terminal look: the app's dark header with the amber
rule, Plex Mono figures, uppercase section labels on panel bars, and striped tables. **Only the presentation
changes.** Data, sections, order, conditions, quips, subjects and the plain-text part stay as they are, apart
from the few wording changes listed under "Copy changes".

## References

- `docs/design/email-redesign/{daily,weekly,monthly,yearly}.html`: the target design for each email, filled
  with the same values as the `EmailPreviews` samples. Open them in a browser. They are **visual targets
  only**: they use flex, grid and a Google Font, which the real emails must not rely on (see Constraints).
  Match them in spacing, type sizes, colours and structure, not in markup.
- `docs/design.md` and `frontend/src/styles/tokens.css`: the app's design tokens. The colours below come from
  the light palette.
- Current code: `EmailWriter` (shared builder used by the round-ups), `DailySummaryRenderer` (builds its own
  HTML today), `RoundupRenderer`, `EmailFormat` (colours, formatting, the "What happened" block), `EmailLogo`.
- Samples: `./gradlew renderEmails` writes every sample to `backend/build/emails/`;
  `npm run screenshots:emails` shoots them at 800 px (desktop) and 375 px (phone).

## Constraints (email HTML)

- Layout with `<table role="presentation">`, `cellpadding="0" cellspacing="0"`, and **inline styles** on
  every element, as `EmailWriter` already does. No flex, no grid, no `position`, no CSS variables, no SVG.
  Background colours go both in `style` and as a `bgcolor` attribute on table cells (for Outlook).
- Container: `width="100%"` with `max-width:640px`, centred, white, `1px solid #d3d8de`, **square corners**
  (the app's radius is 2 px; drop the current 8 px rounding). Page background `#eef0f2`, 24 px body padding.
- Fonts are stacks only. Don't load Plex from the web; the app keeps its fonts local, and most mail clients
  block web fonts anyway.
  - UI: `'IBM Plex Sans',-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif`
  - Numbers and labels: `'IBM Plex Mono',ui-monospace,SFMono-Regular,Menlo,Consolas,monospace`
- It must read well at 375 px (the phone screenshots). The inline styles are the baseline. One small `<style>`
  block in `<head>` may add a `@media (max-width:480px)` rule as an extra (tighter cell padding, hide the
  yearly bar column), but nothing may depend on it.
- Add `<meta name="color-scheme" content="light">` and `<meta name="supported-color-schemes" content="light">`.
  These emails are light-only for now; dark mode is out of scope.
- The logo stays the existing PNG sent by `cid:` (`EmailLogo`), shown at 22 px on the dark header.
- Escape everything through `EmailFormat.esc`, as now.

## Tokens

Replace the colour constants in `EmailFormat` with these (keep them in one place so every email shares them):

| Name | Value | Use |
|---|---|---|
| TEXT | `#0f1216` | body text |
| MUTED | `#525c69` | labels, dates, notes |
| UP | `#08713b` | gains |
| DOWN | `#be1f28` | losses |
| LINK | `#0b55a8` | links, tickers, BUY |
| BORDER | `#d3d8de` | container, panel and table outlines |
| RULE | `#e6e9ed` | lines between rows |
| ZEBRA | `#f8f9fa` | every second table row |
| BAR | `#f3f4f6` | panel title bars, footer |
| PAGE | `#eef0f2` | page background |
| HEADER_BG | `#11151a` | header and button |
| HEADER_TEXT | `#e8ecf0` | wordmark |
| HEADER_MUTED | `#a3adb9` | period label in the header |
| AMBER | `#f5a524` | header rule, button text |
| FILING / FILING_BG | `#8a4b00` / `#fff0d6` | "AI generated" badge, SELL tag |
| WARNING_TEXT / _BG / _BORDER | `#6e4600` / `#fff4dc` / `#e8c77a` | the stale-snapshot notice |
| HIGHLIGHT | `#fffaf0` | the yearly "expected in 2027" row |

Gains and losses keep their explicit `+` / `−` signs, as now, so colour is never the only signal.

## Building blocks

Put these in `EmailWriter` as methods and move `DailySummaryRenderer` onto `EmailWriter` too, so all four
emails are built from the same pieces. The plain-text part keeps being written alongside, as now.

1. **Header.** A full-width dark cell (`HEADER_BG`), `border-bottom:2px solid AMBER`, padding 14 px 24 px.
   Left: the logo, then `FOLIO` in mono, 14 px, weight 600, letter-spacing 0.14em, `HEADER_TEXT`. Right, in
   the same row: the period label in mono, 11 px, letter-spacing 0.06em, `HEADER_MUTED`, upper case:
   `DAILY · MON 14 DEC`, `WEEKLY · W/E FRI 11 DEC`, `MONTHLY · NOVEMBER 2026`, `YEARLY · 2026 IN REVIEW`.
   For a week "so far", use `WEEKLY · SO FAR`. The label may wrap under the wordmark on a phone.
2. **Greeting and quip.** Greeting 14 px; quip below it in italic, 13 px, `MUTED`, 4 px gap. 24 px side padding
   from here down.
3. **Stale notice** (daily, when `s.stale()`): the existing sentence in a box with the warning colours, a 1 px
   border, 13 px, 8 px 12 px padding, under the quip.
4. **Hero.**
   - Label `PORTFOLIO VALUE` (yearly: `PORTFOLIO VALUE · 31 DEC 2026`) in mono, 11 px, upper case,
     letter-spacing 0.06em, `MUTED`.
   - The value in mono, 34 px, weight 600.
   - The change line in mono, 15 px: amount and percent in the change colour, weight 600, separated by two
     spaces and **without brackets** (`+£386.12  +0.81%`), then `since Fri 11 Dec` (round-ups: `this week,
     since …`, `this month, since …`, `this year, since …`) in 13 px `MUTED`, weight 400.
   - Comparison lines (weekly "Last week", monthly "October · Nov 2025") in mono, 12 px: label `MUTED`,
     figures coloured.
   - A **three-cell strip** underneath: 1 px `BORDER` lines above and below, cells divided by 1 px `RULE`
     lines. The cells are Total gain (the £ figure coloured, weight 600, with the % in 12 px under it), Paid in,
     and Cash. Each has a mono 11 px upper-case label over a 14 px mono weight-600 figure.
   - If a figure is missing, leave its cell out. If none are known, leave the strip out.
   - Cases that show no change ("Tracking began on …", the daily first snapshot) keep their existing muted
     line where the change line would go.
5. **Panel.** Every titled section (`EmailWriter.table`, and the daily's own sections) becomes a panel, with
   20 px between panels:
   - A box with a 1 px `BORDER`.
   - A title bar on `BAR`, with a 1 px `BORDER` line under it and 8 px 16 px padding.
   - The title on the left in mono, 11 px, upper case, letter-spacing 0.06em, `TEXT`, weight 500.
   - The note on the right. A count or verdict is upper case in `MUTED` (`YOU BEAT 2 OF 3`, `38 TRADES`). A
     money total is mono, 13 px, weight 600, `TEXT` (`£120.62`).
6. **Table rows** inside a panel:
   - 13 px text, 7 px 16 px cell padding.
   - A 1 px `RULE` line between rows, none under the last.
   - Every second row on `ZEBRA`.
   - First column in the UI font. Other columns are right-aligned, `white-space:nowrap`, in mono.
   - Numeric columns have a fixed width of 104 px, so tables that stack (gainers over fallers) line up.
   - An optional column-header row: mono, 10.5 px, upper case, `MUTED`, white background.
   - A footnote row: 12 px `MUTED`, with a `RULE` line above.
7. **What happened.**
   - A panel titled `WHAT HAPPENED`. On the right of its bar goes a badge reading **`AI GENERATED`**: mono,
     10.5 px, letter-spacing 0.06em, `FILING` text on `FILING_BG`, 2 px 6 px padding, 2 px radius.
   - CLAUDE.md requires this label beside AI text. The fixed lines (`NOTHING_HAPPENED`, `SUMMARY_FAILED`) get
     no badge, as now.
   - Inside the panel, a line that isn't a company line is the lead, weight 500.
   - Company lines show the company name in bold, with the sentence underneath in `#2b323b`. Each sits in an
     8 px block, with `RULE` lines between them and 16 px side padding.
   - No tickers: the summary only has names.
8. **Against the market.**
   - Column headers `INDEX`, `TODAY` / `WEEK` / `MONTH` / `YEAR`, then `YOU VS IT`.
   - "Your portfolio" is the first row, in weight 600, with `—` in the last column. Add that row to the daily
     too.
   - The last column becomes the signed difference in points, coloured, e.g. `+0.46 pts` or `−0.29 pts`,
     replacing "Beat it by …" and "Behind by …".
   - The note in the bar stays the existing headline (`YOU BEAT 2 OF 3`).
9. **Top movers.** One panel, `TOP MOVERS`, with the period on the right (`TODAY`, `THIS WEEK`, `THIS MONTH`,
   `2026`). It replaces the separate "Top gainers" and "Top fallers" sections.
   - Inside are two tables, each with a column-header row (`▲ GAINERS` in `UP`, `▼ FALLERS` in `DOWN`, then
     `%` and `£`). A 1 px `BORDER` line separates the two tables.
   - Each row starts with the ticker in mono, 12 px, weight 600, `LINK` colour, then a 6 px gap and the name.
     The brackets around the symbol go.
   - The % is coloured. The £ is in `TEXT` (no longer muted), or `—` when it's unknown.
   - Leave out an empty table, and the whole panel when both are empty.
10. **Best and worst days.**
    - The rows become: a label column (`BEST`, `WORST`, `NEW HIGH` in mono 11 px upper case, `MUTED`,
      72 px wide), then the date, then £ and % as separate coloured columns.
    - The new-high value is in weight 600, with the % cell empty.
11. **Activity.**
    - Each row starts with a 44 px tag in mono, 11 px, weight 600: `BUY` in `LINK`, `SELL` in `FILING`, and
      `IN` / `OUT` in `MUTED` for paid in and withdrawn.
    - A sale's realised profit or loss follows the name in coloured mono at 12 px. The date is mono `MUTED`,
      and the value stays right-aligned in `TEXT`.
    - "…and N more trades" is a muted full-width row, and links to the app when `appUrl` is known.
    - The bar note is the trade count (`7 TRADES`), plus ` · £500.00 PAID IN` when money was paid in.
12. **Dividends received / expected / top payers.**
    - In the bar: the total as a money note, `£120.62`. Expected amounts get a leading `~` (`~£100.10`).
    - Expected titles get their range after a middot: `DIVIDENDS EXPECTED · 14–18 DEC`,
      `DIVIDENDS EXPECTED · DECEMBER`.
    - "going by last year's payments" moves to a footnote row: `Estimated from last year's payments.`
    - Expected dates show as `~Thu 17 Dec` instead of "around Thu 17 Dec".
    - Top payers: the total plus `2.81% on cost` in muted 12 px.
    - The 2027 estimate becomes a highlighted last row on `HIGHLIGHT`: the sentence on the left and `~£1,260`
      in mono, weight 600, on the right.
13. **Month by month** (yearly).
    - Columns: `MONTH`, `END VALUE`, `CHANGE`, a bar column and `DIVIDENDS` (`—` when there are none). The
      "div" suffix goes.
    - **The bar** is a 120 px nested table: two 60 px halves split by a 1 px `#aab2bc` line. A gain draws a
      `UP` cell rightwards from the centre and a loss a `DOWN` cell leftwards, 8 px tall. Its width is
      `round(|change| / max|change| × 56)` px, at least 2 px. Use fixed-width cells with `bgcolor`, no
      positioning.
    - The best and worst months are in bold.
    - The bar note is `BEST DEC · WORST MAR`. High and low move to a footer row in mono:
      `HIGH £48,420 Thu 31 Dec` on the left and `LOW £40,210 Tue 13 Jan` on the right, each label `MUTED`.
14. **Year against year** (yearly): the column-header row shows the two years. Investment return shows the £,
    then the % in 12 px, and its 2026 cell is weight 600.
15. **Button.** Shown only when `appUrl` is known. A bulletproof button: a table cell with `bgcolor` and
    `style` `HEADER_BG` and a 2 px radius, holding a link with mono, 12 px, weight 600, letter-spacing 0.1em,
    `AMBER` text and 12 px 20 px padding: `OPEN FOLIO →`. It sits 28 px below the last panel.
16. **Footer.** A full-width row on `BAR` with a 1 px `BORDER` line above, 14 px 24 px padding and 12 px
    `MUTED` text.
    - Left: `Folio · daily update`, `· weekly round-up`, `· monthly round-up` or `· year in review`.
    - Right: an `Email settings` link to `appUrl + "/account"`, where the email settings live. Show it only
      when `appUrl` is known.

## Copy changes

These are the only wording changes. Make the plain-text part match them where it says the same thing, so the
two parts still carry the same content:

- "Against the market" verdicts become point differences (`+0.46 pts`). The plain text may keep
  "Beat it by" if that reads better there.
- No brackets around percentages in the hero.
- Tickers come before names, without brackets, in the HTML movers. The plain text can keep `Name (SYM)`.
- "around" becomes `~` for expected dividends in the HTML.
- The new header period label and footer line, which have no plain-text counterpart.

## Every case still works

Check each `EmailPreviews` sample, not just the four in the references:

- `daily-stale`: the warning box; no total-gain cell when it's unknown.
- `daily-first`: no change, quip or tables. The hero, button and footer still look complete.
- `weekly-so-far`: "so far" wording; no dividends, trades or expected sections.
- `weekly-first`: the change since tracking began, and no "What happened".
- Every `null` and empty-list branch that leaves something out today still leaves it out, with no empty panel
  left behind.

## Done when

- All samples render to match the references at 800 px and read cleanly at 375 px:
  `./gradlew renderEmails`, then `npm run screenshots:emails`.
- `DailySummaryRendererTest`, `RoundupRendererTest`, `EmailPreviewsTest` and the rest of the email tests pass,
  updated for the new markup and copy. Keep the assertions about content and the AI label.
- The plain-text parts are unchanged apart from the copy changes above.
- No flex, grid, `position`, CSS variables, web fonts or SVG in the generated HTML.
