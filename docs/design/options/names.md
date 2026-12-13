# Name options

"News Tracker" describes one feature, not the app. These names aim at what it is: a personal tracker for
shares owned and watched, mostly London-listed. Clash checks were quick web searches (December 2026), not a
trademark search. That matters little for a private, LAN-only app, but it would matter if it were ever published.

| # | Name | Why it fits | Tone | Suits | Clashes |
|---|------|-------------|------|-------|---------|
| 1 | **Paternoster** (top pick) | Paternoster Square, the home of the London Stock Exchange. A London-market name that doesn't say "stocks app". It is distinctive, easy to say and works as a wordmark. | Understated, editorial | Broadsheet (also Quiet) | No finance product found under this name. It is a place name, also used by unrelated firms. |
| 2 | **Holdfast** | Your holdings, and holding fast: a long-term investor checking in, not trading. | Understated, steady | Quiet | No finance app found. It is a common word with unrelated uses (rigging, gaming). |
| 3 | **Tape** | "Reading the tape": the ticker strip, prices and news as they print. Short, and good as a monospaced wordmark. | Terminal-like, terse | Terminal | Close to **Tickertape**, a large Indian investing app (US and Indian stocks). "Tape" on its own is generic. |
| 4 | **Threadneedle** | Threadneedle Street, the Bank of England and the old City. Strongly British. | Editorial, establishment | Broadsheet | **Clash:** Columbia Threadneedle Investments, a major asset manager with UK retail funds. Avoid if the app is ever public. |
| 5 | **Bellwether** | A bellwether share signals where its sector is heading, so it suits a tracker of a few companies. | Editorial | Broadsheet or Quiet | A wealth-management app called Bellwether exists (India), and it is a common finance term, so it isn't very distinctive. |
| 6 | **Square Mile** | The City of London. It immediately says UK markets. | Editorial | Broadsheet | **Clash:** Titan Square Mile (formerly Square Mile Investment Consulting & Research), a UK investment research firm. |
| 7 | **First Light** | The 07:00 RNS release and the morning check: what's new for my companies before the open. | Calm, understated | Quiet | Not checked in depth. A common phrase with unrelated brands, none of them a share tracker that I know of. |
| 8 | **Pennyweight** | London prices are in pence. A slightly wry, very British name. | Wry, understated | Quiet or Terminal | Not checked in depth. It is an old unit of weight, with no finance product that I know of. |

The direction screenshots use **Tape** (Terminal), **Paternoster** (Broadsheet) and **Holdfast** (Quiet), so
you can see each name as a wordmark. Any name can go with any direction.

## Applying the chosen name (stage 3)

The name changes in one place in the code (`frontend/src/lib/brand.ts`), plus the `<title>` in
`frontend/index.html`, the favicon and `docs/design.md`. Code identifiers stay as they are (the
`app.newstracker` package, compose service and database names, the repo folder).
