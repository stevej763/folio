/**
 * The mock API: in-memory state and request handling, independent of any HTTP server so the rules are
 * easy to follow. The Vite plugin (plugin.ts) feeds requests in and writes the responses out.
 */
import type {
  BlockedPublisher,
  Company,
  FeedItem,
  Holding,
  Portfolio,
  ProviderInfo,
  Storage,
  SummaryStatus,
  TriageStatus,
  AiSettings,
  Trading212Status,
  BrokerDividend,
  BrokerOrder,
  DividendSummary,
  BankHolidayStatus,
  EmailPreview,
  EmailSettings,
  EmailSettingsInput,
  RoundupKind,
  WatchlistItem,
  WatchlistItemInput,
} from '../api/types.ts'
import {
  buildBlocked,
  buildCursors,
  buildFeed,
  buildIndices,
  buildProviders,
  buildQuotes,
  buildWatchlist,
  findCompany,
  FX_DATE_DAYS_AGO,
  GBP_USD,
  searchCatalogue,
} from './fixtures.ts'
import { buildContributions, buildHistory, buildMovements, buildSnapshotStatus } from './history.ts'
import { iso, londonAt, minutesAgo, mockNow } from './time.ts'

/** How the signed-in state starts: chosen with ?auth=… (see the README). */
export type AuthMode = 'signed-in' | 'signed-out' | 'first-run'

/** Per-browser scenario, chosen with ?mock=… and kept in a cookie. */
export interface Scenario {
  /**
   * empty: no watchlist, feed or market data. error: data endpoints fail (500). partial: a holding has
   * no price, so totals are partial. down: every request fails, as if the server can't be reached.
   */
  data: 'normal' | 'empty' | 'error' | 'partial' | 'down'
  /** Delay every API response, to see loading states. */
  slow: boolean
  /** Refuse the live stream, to see the disconnected ticker. */
  offline: boolean
}

export const DEFAULT_SCENARIO: Scenario = { data: 'normal', slow: false, offline: false }

export interface MockResponse {
  status: number
  body?: unknown
}

const json = (body: unknown, status = 200): MockResponse => ({ status, body })
const problem = (status: number, detail: string): MockResponse => ({ status, body: { status, detail } })
const noContent: MockResponse = { status: 204 }

export const MOCK_USERNAME = 'steve'

/** Email set up and switched on, last sent this morning. */
function buildEmailSettings(): EmailSettings {
  return {
    enabled: true,
    recipient: 'steve@example.com',
    sendTime: '07:30',
    mailConfigured: true,
    from: 'folio@example.com',
    lastSentOn: mockNow().toISOString().slice(0, 10),
    lastAttemptAt: null,
    lastError: null,
    roundups: [
      { kind: 'WEEKLY', enabled: true, lastSentOn: null, lastAttemptAt: null, lastError: null },
      { kind: 'MONTHLY', enabled: true, lastSentOn: null, lastAttemptAt: null, lastError: null },
      { kind: 'YEARLY', enabled: false, lastSentOn: null, lastAttemptAt: null, lastError: null },
    ],
    whatHappened: true,
    aiAvailable: true,
  }
}

/** The AI section as the real emails lay it out, from an overview and a line per company; nothing when off. */
function whatHappenedRow(email: EmailSettings, overview: string, companies: [string, string][]): string {
  if (!email.whatHappened) return ''
  const block = '<div style="font-size:14px;line-height:1.5;padding-top:8px">'
  return (
    `<tr><td><div style="font-size:13px;font-weight:600;padding-top:24px">What happened ` +
    `<span style="font-weight:400;color:#6b7280">AI generated</span></div>` +
    `${block}${overview}</div>` +
    companies.map(([name, news]) => `${block}<strong>${name}</strong><br>${news}</div>`).join('') +
    `</td></tr>`
  )
}

/** A round-up with made-up figures in the real layout, for the Account page's preview. */
function buildRoundupPreview(now: Date, email: EmailSettings, kind: RoundupKind): EmailPreview {
  const green = '#1a7f37'
  const red = '#c62828'
  const muted = '#6b7280'
  const cell = 'padding:4px 0;border-top:1px solid #e7e5e4'
  const yesterday = new Date(now)
  yesterday.setDate(yesterday.getDate() - 1)
  const year = yesterday.getFullYear()
  const month = yesterday.toLocaleDateString('en-GB', { month: 'long' })
  const friday = new Date(yesterday)
  friday.setDate(friday.getDate() + ((5 - friday.getDay() + 7) % 7))
  const word = kind === 'WEEKLY' ? 'week' : kind === 'MONTHLY' ? 'month' : 'year'
  const subject = {
    WEEKLY: `Weekly Portfolio Round-up for w/e ${friday.toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })}`,
    MONTHLY: `Monthly Portfolio Round-up for ${month}`,
    YEARLY: `${year} Portfolio Review`,
  }[kind]
  const fridayLong = friday.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'short' })
  const greeting = {
    WEEKLY: `weekly round-up for the week ending ${fridayLong}`,
    MONTHLY: `monthly round-up for ${month} ${year}`,
    YEARLY: `review of ${year}`,
  }[kind]
  const line = (style: string, body: string) => `<tr><td><div style="${style}">${body}</div></td></tr>`
  const colourOf = (c: string) =>
    c.startsWith('+') || c.startsWith('Beat') ? green : c.startsWith('−') || c.startsWith('Behind') ? red : ''
  const td = (c: string, i: number) =>
    `<td${i ? ' align="right"' : ''} style="${cell}${i ? ';padding-left:12px' : ''}` +
    `${colourOf(c) ? `;color:${colourOf(c)}` : ''}">${c}</td>`
  const table = (title: string, note: string, rows: string[][]) =>
    `<tr><td><div style="font-size:13px;font-weight:600;padding-top:24px;padding-bottom:4px">${title}` +
    (note ? ` <span style="font-weight:400;color:${muted}">${note}</span>` : '') +
    `</div><table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="font-size:14px">` +
    rows.map((r) => `<tr>${r.map(td).join('')}</tr>`).join('') +
    '</table></td></tr>'
  const sections =
    kind === 'YEARLY'
      ? table(`${year} against ${year - 1}`, 'investment return since tracking began', [
          ['', String(year), String(year - 1)],
          ['Investment return', '+£2,104.50 (+4.56%)', '—'],
          ['Paid in', '£6,000.00', '£9,500.00'],
          ['Dividends', '£1,284.16', '£902.47'],
          ['Realised gains', '+£412.80', '+£118.05'],
          ['Trades', '38', '51'],
        ]) +
        table('Top dividend payers', '£1,284.16 in all, 3.05% on cost', [
          ['Legal &amp; General', '£312.40'],
          ['British American Tobacco', '£268.75'],
          ['Vanguard FTSE All-World', '£201.02'],
        ])
      : table('Against the market', 'You beat 2 of 3.', [
          ['Your portfolio', '+1.42%', ''],
          ['FTSE 100', '+0.88%', 'Beat it by 0.54 pts'],
          ['FTSE 250', '+1.96%', 'Behind by 0.54 pts'],
          ['S&amp;P 500', '+0.31%', 'Beat it by 1.11 pts'],
        ]) +
        table('Best and worst days', '', [
          ['Best: Wed', '+£388.20 (+0.81%)'],
          ['Worst: Mon', '−£140.05 (−0.29%)'],
        ]) +
        table('Dividends received', '£42.18 in all', [['Legal &amp; General', 'Tue', '£42.18']]) +
        table('Activity', '', [
          ['Paid in', '', '£500.00'],
          ['Bought Games Workshop', 'Thu', '£250.00'],
        ]) +
        table(
          `Dividends expected ${kind === 'WEEKLY' ? 'next week' : 'next month'}`,
          'about £61.30, going by last year’s payments',
          [
            ['Unilever', 'around Fri', '£38.90'],
            ['National Grid', 'around Tue', '£22.40'],
          ],
        )
  const html =
    `<!DOCTYPE html><html><body style="margin:0;padding:24px;background:#f5f5f4;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#1c1917">` +
    `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:560px;margin:0 auto;background:#ffffff;border-radius:8px;padding:24px">` +
    line('font-size:15px', `Hi Steve, here’s your ${greeting}.`) +
    line(
      `font-size:15px;font-style:italic;color:${muted};padding-top:12px`,
      `A good ${word}. Nothing flashy, just quietly going the right way.`,
    ) +
    line('font-size:32px;font-weight:600;padding-top:20px', '£48,213.07') +
    line(
      `font-size:16px;font-weight:600;color:${green}`,
      `+£676.30 (+1.42%) <span style="font-weight:400;color:${muted}">this ${word}</span>`,
    ) +
    (kind === 'YEARLY'
      ? ''
      : line(
          'font-size:14px;padding-top:4px',
          `<span style="color:${muted}">Last ${word}: </span><span style="color:${red}">−£212.44 (−0.44%)</span>`,
        )) +
    line(
      `font-size:13px;color:${muted};padding-top:8px`,
      `Total gain <span style="color:${green}">+£6,213.07 (+14.79%)</span> on £42,000.00 paid in · Cash £312.40`,
    ) +
    (kind === 'YEARLY'
      ? ''
      : whatHappenedRow(email, `Results led the ${word}.`, [
          ['Lloyds Banking Group', 'Income was higher.'],
          ['Games Workshop', 'Trading was ahead of its expectations.'],
          ['Rolls-Royce', 'A long-term engine maintenance contract has been won.'],
        ])) +
    sections +
    '</table></body></html>'
  return { subject, from: email.from, to: email.recipient, html, text: '' }
}
/** The last weekday before today, as the email names it ("Friday 11 Dec"). */
function lastClose(now: Date): Date {
  const d = new Date(now)
  do d.setDate(d.getDate() - 1)
  while (d.getDay() === 0 || d.getDay() === 6)
  return d
}

/** A copy of the real email's layout with made-up figures, for the Account page's preview. */
function buildEmailPreview(now: Date, email: EmailSettings): EmailPreview {
  const day = lastClose(now).toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'short' })
  const green = '#1a7f37'
  const red = '#c62828'
  const muted = '#6b7280'
  const cell = 'padding:4px 0;border-top:1px solid #e7e5e4'
  const rows = (items: [string, string, string, string][]) =>
    items
      .map(
        ([name, pct, colour, extra]) =>
          `<tr><td style="${cell}">${name}</td><td align="right" style="${cell};color:${colour}">${pct}</td>` +
          `<td align="right" style="${cell};padding-left:12px;color:${extra.startsWith('Behind') ? red : extra.startsWith('Beat') ? green : muted}">${extra}</td></tr>`,
      )
      .join('')
  const table = (heading: string, body: string) =>
    `<tr><td><div style="font-size:13px;font-weight:600;padding-top:24px;padding-bottom:4px">${heading}</div>` +
    `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="font-size:14px">${body}</table></td></tr>`
  const html =
    `<!DOCTYPE html><html><body style="margin:0;padding:24px;background:#f5f5f4;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#1c1917">` +
    `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:520px;margin:0 auto;background:#ffffff;border-radius:8px;padding:24px">` +
    `<tr><td><div style="font-size:15px">Hi Steve, here’s your daily portfolio update for ${day}.</div></td></tr>` +
    `<tr><td><div style="font-size:15px;font-style:italic;color:${muted};padding-top:12px">Green across the board. Try not to tell everyone at once.</div></td></tr>` +
    `<tr><td><div style="font-size:32px;font-weight:600;padding-top:20px">£48,213.07</div></td></tr>` +
    `<tr><td><div style="font-size:16px;font-weight:600;color:${green}">+£402.18 (+0.84%) <span style="font-weight:400;color:${muted}">since the day before</span></div></td></tr>` +
    `<tr><td><div style="font-size:13px;color:${muted};padding-top:8px">Total gain <span style="color:${green}">+£6,213.07 (+14.79%)</span> on £42,000.00 paid in &middot; Cash £312.40</div></td></tr>` +
    whatHappenedRow(email, 'Guidance and dividends led today.', [
      ['Rolls-Royce', 'Full-year profit is expected at the top of guidance.'],
      ['Games Workshop', 'A dividend has been declared.'],
      ['Lloyds Banking Group', 'A change of finance director is confirmed.'],
    ]) +
    table(
      `Against the market <span style="font-weight:400;color:${muted}">You beat 2 of 3.</span>`,
      rows([
        ['FTSE 100', '+0.40%', green, 'Beat it by 0.44 pts'],
        ['FTSE 250', '+1.10%', green, 'Behind by 0.26 pts'],
        ['S&amp;P 500', '−0.20%', red, 'Beat it by 1.04 pts'],
      ]),
    ) +
    table(
      'Top gainers',
      rows([
        ['Rolls-Royce Holdings <span style="color:#6b7280">RR.L</span>', '+3.12%', green, '+£96.40'],
        ['Games Workshop <span style="color:#6b7280">GAW.L</span>', '+1.85%', green, '+£41.22'],
      ]),
    ) +
    table(
      'Top fallers',
      rows([['Lloyds Banking Group <span style="color:#6b7280">LLOY.L</span>', '−1.40%', red, '−£18.75']]),
    ) +
    '</table></body></html>'
  return { subject: `Daily Portfolio Update for ${day}`, from: email.from, to: email.recipient, html, text: '' }
}

function buildBankHolidays(now: Date): BankHolidayStatus {
  const year = now.getFullYear()
  return {
    known: 75,
    next: { day: `${year}-12-25`, title: 'Christmas Day' },
    knownUntil: `${year + 3}-12-26`,
    lastSync: { at: new Date(now.getTime() - 3 * 3_600_000).toISOString(), saved: 75, error: null },
  }
}

/** The .env default password: signs in only until a permanent password is chosen (first-run mode). */
export const MOCK_DEFAULT_PASSWORD = 'default-password'
/** The permanent password in signed-in and signed-out modes. */
export const MOCK_PASSWORD = 'mock-password'
const MAX_FAILED_LOGINS = 5

export class MockApi {
  private now = mockNow()
  private watchlist: WatchlistItem[] = []
  private feed: FeedItem[] = []
  private blocked: BlockedPublisher[] = []
  private providers: ProviderInfo[] = []
  private cursors = buildCursors(this.now)
  private nextWatchlistId = 100
  private nextBlockedId = 100
  private brokerSyncedAt = new Date(this.now.getTime() - 4 * 60_000).toISOString()
  private signedInState = true
  /** null until a permanent password is chosen: only the default password signs in. */
  private password: string | null = MOCK_PASSWORD
  private failedLogins = 0
  private email: EmailSettings = buildEmailSettings()
  private ai: AiSettings = { filingSummaries: true, newsTriage: true, available: true }

  constructor(auth: AuthMode = 'signed-in') {
    this.reset(auth)
  }

  /** Back to the starting data, with fresh times. */
  reset(auth: AuthMode) {
    this.now = mockNow()
    this.watchlist = buildWatchlist(this.now)
    this.feed = buildFeed(this.now)
    this.blocked = buildBlocked(this.now)
    this.providers = buildProviders(this.now)
    this.cursors = buildCursors(this.now)
    this.failedLogins = 0
    this.email = buildEmailSettings()
    this.ai = { filingSummaries: true, newsTriage: true, available: true }
    this.password = auth === 'first-run' ? null : MOCK_PASSWORD
    this.signedInState = auth !== 'signed-out'
  }

  /** A new item from the live stream: it is stored, so the feed shows it after its refresh too. */
  addLiveItem(item: FeedItem) {
    this.feed.unshift(item)
  }

  /** Whether the stream should push this item (it must match the default feed: relevant, not routine, not blocked). */
  isTickerWorthy(item: FeedItem): boolean {
    return !item.noisy && !this.isBlocked(item) && this.watchedSymbols().has(item.companies[0]?.symbol ?? '')
  }

  /** Signed in with full access (not just to choose a password): the live stream needs this. */
  get signedIn() {
    return this.signedInState && this.password !== null
  }

  handle(method: string, url: URL, body: unknown, scenario: Scenario): MockResponse {
    const path = url.pathname
    if (scenario.data === 'down') return problem(503, 'Service Unavailable')
    if (path.startsWith('/api/auth/')) return this.auth(method, path, body)
    if (!this.signedIn) return problem(401, 'Unauthorized')
    if (scenario.data === 'error') return problem(500, 'Mock server error (scenario "error")')
    return this.data(method, path, url.searchParams, body, scenario)
  }

  private auth(method: string, path: string, body: unknown): MockResponse {
    const me = () => ({ username: MOCK_USERNAME, passwordChangeRequired: this.password === null })
    if (path === '/api/auth/me' && method === 'GET') {
      return this.signedInState ? json(me()) : { status: 401 }
    }
    if (path === '/api/auth/login' && method === 'POST') {
      if (this.failedLogins >= MAX_FAILED_LOGINS) return { status: 429 }
      const form = body as URLSearchParams
      const expected = this.password ?? MOCK_DEFAULT_PASSWORD
      if (form.get('username') === MOCK_USERNAME && form.get('password') === expected) {
        this.failedLogins = 0
        this.signedInState = true
        return noContent
      }
      this.failedLogins++
      return { status: 401 }
    }
    if (path === '/api/auth/password' && method === 'POST') {
      if (!this.signedInState) return { status: 401 }
      const change = body as { currentPassword: string; newPassword: string }
      if (change.currentPassword !== (this.password ?? MOCK_DEFAULT_PASSWORD)) {
        return problem(400, 'Current password is wrong.')
      }
      if ((change.newPassword ?? '').length < 10)
        return problem(400, 'The new password must be at least 10 characters.')
      this.password = change.newPassword
      return json(me())
    }
    if (path === '/api/auth/logout' && method === 'POST') {
      this.signedInState = false
      return noContent
    }
    return problem(404, 'Not found')
  }

  private data(method: string, path: string, params: URLSearchParams, body: unknown, scenario: Scenario): MockResponse {
    const empty = scenario.data === 'empty'
    const route = `${method} ${path}`
    let m: RegExpMatchArray | null

    if (route === 'GET /api/settings/email') {
      if (empty) {
        return json({ ...this.email, mailConfigured: false, from: null, lastSentOn: null, aiAvailable: false })
      }
      if (scenario.data === 'partial') {
        return json({
          ...this.email,
          lastSentOn: null,
          lastAttemptAt: new Date(this.now.getTime() - 20 * 60_000).toISOString(),
          lastError: '535 5.7.8 Username and Password not accepted.',
          roundups: this.email.roundups.map((r) =>
            r.kind === 'WEEKLY' ? { ...r, lastAttemptAt: this.now.toISOString(), lastError: '421 Try again later' } : r,
          ),
        })
      }
      return json(this.email)
    }
    if (route === 'GET /api/settings/email/preview') {
      if (empty) return problem(409, 'There are no portfolio snapshots yet: the first is taken just after midnight.')
      const kind = (params.get('kind') ?? 'daily').toUpperCase()
      if (kind === 'WEEKLY' || kind === 'MONTHLY' || kind === 'YEARLY') {
        return json(buildRoundupPreview(this.now, this.email, kind))
      }
      return json(buildEmailPreview(this.now, this.email))
    }
    if (route === 'GET /api/calendar/holidays/status' || route === 'POST /api/calendar/holidays/sync') {
      if (empty) return json({ known: 0, next: null, knownUntil: null, lastSync: null })
      return json(buildBankHolidays(this.now))
    }
    if (route === 'PUT /api/settings/email') return this.saveEmailSettings(body as EmailSettingsInput)
    if (route === 'POST /api/settings/email/test') {
      if (empty) return problem(409, "Email isn't set up: add SMTP_HOST to .env.")
      if (!this.email.recipient) return problem(409, 'Save a recipient first.')
      return noContent
    }

    if (route === 'GET /api/watchlist') return json(empty ? [] : this.watchlist)
    if (route === 'POST /api/watchlist') return this.addToWatchlist(body as WatchlistItemInput & { symbol: string })
    if ((m = path.match(/^\/api\/watchlist\/(\d+)$/))) {
      const id = Number(m[1])
      if (method === 'PUT') return this.updateWatchlist(id, body as WatchlistItemInput)
      if (method === 'DELETE') {
        this.watchlist = this.watchlist.filter((w) => w.id !== id)
        return noContent
      }
    }

    if (route === 'GET /api/companies/search') return json(searchCatalogue(params.get('q') ?? ''))
    if ((m = path.match(/^\/api\/companies\/([^/]+)$/)) && method === 'GET') {
      const company = findCompany(decodeURIComponent(m[1]))
      return company ? json(company) : problem(404, `Unknown company: ${decodeURIComponent(m[1])}`)
    }

    if ((m = path.match(/^\/api\/companies\/([^/]+)\/asset-type$/)) && method === 'PUT') {
      const company = findCompany(decodeURIComponent(m[1]))
      if (!company) return problem(404, `Unknown company: ${decodeURIComponent(m[1])}`)
      const { assetType } = body as { assetType: Company['assetType'] }
      if (assetType !== 'STOCK' && assetType !== 'ETF' && assetType !== 'FUND')
        return problem(400, 'Invalid asset type')
      company.assetType = assetType
      return json(company)
    }

    if (route === 'GET /api/quotes') {
      const all = buildQuotes(this.now)
      const wanted = (params.get('symbols') ?? '').split(',').map((s) => s.trim().toUpperCase())
      return json(Object.fromEntries(wanted.filter((s) => all[s]).map((s) => [s, all[s]])))
    }
    if (route === 'GET /api/portfolio') return json(this.portfolio(empty, scenario.data === 'partial'))
    if (route === 'GET /api/market/indices') return json(empty ? [] : buildIndices(mockNow()))

    if (route === 'GET /api/feed') return json(empty ? { items: [], nextCursor: null } : this.feedPage(params))
    if ((m = path.match(/^\/api\/articles\/(\d+)\/keep$/))) {
      const article = this.feed.find((f) => f.kind === 'NEWS' && f.id === Number(m![1]))
      if (!article) return problem(404, 'No such article')
      if (method === 'PUT') article.kept = true
      else if (method === 'DELETE') article.kept = false
      return noContent
    }

    if (route === 'GET /api/trading212/status') return json(this.trading212(empty))
    if (route === 'GET /api/trading212/orders') {
      const symbol = params.get('symbol')?.toUpperCase()
      return json(empty ? [] : this.brokerOrders().filter((o) => !symbol || o.symbol === symbol))
    }
    if (route === 'GET /api/trading212/dividends') {
      const symbol = params.get('symbol')?.toUpperCase()
      return json(empty ? [] : this.brokerDividends().filter((d) => !symbol || d.symbol === symbol))
    }
    if (route === 'GET /api/trading212/dividends/summary') {
      return json(empty ? [] : summariseDividends(this.brokerDividends(), this.now))
    }
    if (route === 'POST /api/trading212/sync') {
      this.brokerSyncedAt = mockNow().toISOString()
      return json({ status: 'started' }, 202)
    }

    if (route === 'GET /api/portfolio/history') {
      const from = params.get('from')
      return json(empty ? [] : buildHistory(this.now).filter((p) => !from || p.date >= from))
    }
    if (route === 'GET /api/portfolio/contributions') {
      return json(
        empty
          ? { netContributed: 0, averageMonthly: null, firstDeposit: null, movements: [] }
          : buildContributions(this.now),
      )
    }
    if (route === 'GET /api/portfolio/history/status') return json(buildSnapshotStatus(this.now, empty))
    if (route === 'POST /api/portfolio/history/snapshot') {
      return json({
        asOf: mockNow().toISOString().slice(0, 10),
        at: mockNow().toISOString(),
        saved: ['ISA'],
        skipped: [],
      })
    }

    if (route === 'GET /api/admin/ingest/status') return json({ providers: this.providers, cursors: this.cursors })
    if (route === 'POST /api/admin/ingest/run') return this.runProvider(params.get('provider') ?? '')
    if (route === 'GET /api/admin/storage') return json(this.storage())
    if (route === 'GET /api/settings/ai') return json(this.ai)
    if (route === 'PUT /api/settings/ai') {
      this.ai = { ...this.ai, ...(body as Partial<AiSettings>) }
      return json(this.ai)
    }
    if (route === 'GET /api/admin/summaries') return json(this.summaries())
    if (route === 'GET /api/admin/triage') return json(this.triage())
    if (route === 'GET /api/admin/blocked-publishers') return json(this.blocked)
    if (route === 'POST /api/admin/blocked-publishers') {
      const name = String((body as { name?: string })?.name ?? '').trim()
      if (!name) return problem(400, 'A publisher name is required.')
      const existing = this.blocked.find((b) => b.name.toLowerCase() === name.toLowerCase())
      if (existing) return json(existing, 201)
      const added = { id: this.nextBlockedId++, name, blockedAt: mockNow().toISOString() }
      this.blocked.push(added)
      return json(added, 201)
    }
    if ((m = path.match(/^\/api\/admin\/blocked-publishers\/(\d+)$/)) && method === 'DELETE') {
      this.blocked = this.blocked.filter((b) => b.id !== Number(m![1]))
      return noContent
    }

    return problem(404, `No mock for ${route}`)
  }

  private saveEmailSettings(input: EmailSettingsInput): MockResponse {
    const recipient = input.recipient?.trim() || null
    if (recipient && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(recipient)) {
      return problem(400, "That doesn't look like an email address.")
    }
    const roundups = this.email.roundups.map((r) => ({ ...r, enabled: input.roundups?.[r.kind] ?? r.enabled }))
    if ((input.enabled || roundups.some((r) => r.enabled)) && !recipient) {
      return problem(400, 'Add a recipient to turn the emails on.')
    }
    const whatHappened = input.whatHappened ?? this.email.whatHappened
    this.email = { ...this.email, enabled: input.enabled, recipient, sendTime: input.sendTime, roundups, whatHappened }
    return json(this.email)
  }

  private addToWatchlist(input: WatchlistItemInput & { symbol: string }): MockResponse {
    const company = findCompany(input.symbol)
    if (!company) return problem(404, `Unknown company: ${input.symbol}`)
    if (this.watchlist.some((w) => w.company.symbol === company.symbol)) {
      return problem(409, `${company.symbol} is already on your watchlist.`)
    }
    const item: WatchlistItem = {
      id: this.nextWatchlistId++,
      status: input.status,
      shares: input.shares,
      costBasis: input.costBasis,
      costBasisCurrency: input.costBasisCurrency,
      notes: input.notes,
      addedAt: mockNow().toISOString(),
      source: 'MANUAL',
      syncedAt: null,
      company,
    }
    this.watchlist.push(item)
    return json(item, 201)
  }

  private updateWatchlist(id: number, input: WatchlistItemInput): MockResponse {
    const item = this.watchlist.find((w) => w.id === id)
    if (!item) return problem(404, 'No such watchlist item')
    if (
      item.source === 'TRADING212' &&
      (input.status !== item.status || input.shares !== item.shares || input.costBasis !== item.costBasis)
    ) {
      return problem(
        409,
        `${item.company.symbol} is synced from Trading 212: its status, shares and cost can't be edited here`,
      )
    }
    Object.assign(item, input)
    return json(item)
  }

  /** Trading 212 Stocks ISA, with figures roughly matching the owned holdings. */
  private trading212(empty: boolean): Trading212Status {
    const owned = empty ? [] : this.watchlist.filter((w) => w.source === 'TRADING212')
    return {
      configured: true,
      running: false,
      accounts: [
        {
          account: 'ISA',
          lastSyncedAt: this.brokerSyncedAt,
          lastAttemptAt: this.brokerSyncedAt,
          lastError: null,
          positions: owned.length,
          orders: { lastSyncedAt: this.brokerSyncedAt, lastError: null, count: empty ? 0 : this.brokerOrders().length },
          dividends: {
            lastSyncedAt: this.brokerSyncedAt,
            lastError: null,
            count: empty ? 0 : this.brokerDividends().length,
          },
          transactions: {
            lastSyncedAt: this.brokerSyncedAt,
            lastError: null,
            count: empty ? 0 : buildMovements(this.now).length,
          },
          figures: {
            currency: 'GBP',
            totalValue: empty ? 0 : 43_739.45,
            cashAvailable: empty ? 0 : 1_204.66,
            cashInPies: 0,
            cashReserved: 0,
            investedValue: empty ? 0 : 42_534.79,
            investedCost: empty ? 0 : 30_159.63,
            realisedProfitLoss: empty ? 0 : 812.4,
            unrealisedProfitLoss: empty ? 0 : 12_375.16,
            asOf: this.brokerSyncedAt,
          },
        },
      ],
      unmapped: [],
    }
  }

  /** A buy for each synced holding at its average price, plus a part-sale of Lloyds. */
  private brokerOrders(): BrokerOrder[] {
    const orders: BrokerOrder[] = this.watchlist
      .filter((w) => w.source === 'TRADING212' && w.shares && w.costBasis)
      .map((w) => {
        const pence = w.costBasisCurrency === 'GBX'
        const value = w.shares! * w.costBasis! * (pence ? 0.01 : w.costBasisCurrency === 'USD' ? 0.79 : 1)
        return {
          account: 'ISA',
          symbol: w.company.symbol,
          name: w.company.name,
          ticker: t212Ticker(w.company.symbol),
          side: 'BUY',
          orderType: 'MARKET',
          quantity: w.shares!,
          price: w.costBasis,
          priceCurrency: w.costBasisCurrency,
          filledAt: w.addedAt,
          netValue: Math.round(value * 100) / 100,
          walletCurrency: 'GBP',
          realisedProfitLoss: null,
          fees: w.company.market === 'UK' ? Math.round(value * 0.5) / 100 : null,
        }
      })
    orders.push({
      account: 'ISA',
      symbol: 'LLOY.L',
      name: 'Lloyds Banking Group plc',
      ticker: 'LLOYl_EQ',
      side: 'SELL',
      orderType: 'LIMIT',
      quantity: 3000,
      price: 58.1,
      priceCurrency: 'GBX',
      filledAt: iso(londonAt(this.now, 90, 10, 2)),
      netValue: 1743,
      walletCurrency: 'GBP',
      realisedProfitLoss: 171,
      fees: null,
    })
    return orders.sort((a, b) => b.filledAt.localeCompare(a.filledAt))
  }

  private brokerDividends(): BrokerDividend[] {
    const paid = (symbol: string, name: string, daysAgo: number, perShare: number, shares: number): BrokerDividend => ({
      account: 'ISA',
      symbol,
      name,
      ticker: t212Ticker(symbol),
      amount: Math.round(perShare * shares) / 100,
      currency: 'GBP',
      grossPerShare: perShare,
      tickerCurrency: 'GBX',
      quantity: shares,
      paidOn: iso(londonAt(this.now, daysAgo, 9, 0)),
    })
    return [
      paid('HSBA.L', 'HSBC Holdings plc', 20, 7.6, 600),
      paid('LLOY.L', 'Lloyds Banking Group plc', 75, 1.06, 12000),
      paid('HSBA.L', 'HSBC Holdings plc', 190, 7.6, 600),
      paid('AZN.L', 'AstraZeneca PLC', 110, 196.0, 40),
      paid('LLOY.L', 'Lloyds Banking Group plc', 260, 2.11, 12000),
      paid('HSBA.L', 'HSBC Holdings plc', 380, 27.0, 600),
    ].sort((a, b) => b.paidOn.localeCompare(a.paidOn))
  }

  private watchedSymbols(): Set<string> {
    return new Set(this.watchlist.map((w) => w.company.symbol))
  }

  private isBlocked(item: FeedItem): boolean {
    return item.kind === 'NEWS' && this.blocked.some((b) => b.name.toLowerCase() === (item.source ?? '').toLowerCase())
  }

  /** Mirrors FeedController/FeedService: filters, then newest-first keyset paging (the cursor is an offset here). */
  private feedPage(params: URLSearchParams) {
    const status = params.get('status')
    const market = params.get('market')
    const symbol = params.get('symbol')?.toUpperCase()
    const include = params.get('include') ?? 'ALL'
    const includeNoisy = params.get('includeNoisy') === 'true'
    const keptOnly = params.get('keptOnly') === 'true'
    const includeOffTopic = params.get('includeOffTopic') === 'true'
    const minRelevance = Number(params.get('minRelevance') ?? 0.6)
    const q = params.get('q')?.trim().toLowerCase()
    const limit = Math.min(Math.max(Number(params.get('limit') ?? 30), 1), 100)
    const offset = Number(params.get('cursor') ? atob(params.get('cursor')!) : 0)

    const bySymbol = new Map(this.watchlist.map((w) => [w.company.symbol, w]))
    const matches = (item: FeedItem) => {
      // Text search and "kept only" cover news only, as on the server.
      if (item.kind === 'FILING' && (include === 'NEWS' || q || keptOnly)) return false
      if (item.kind === 'NEWS' && include === 'FILINGS') return false
      if (item.noisy && !includeNoisy) return false
      if (this.isBlocked(item)) return false
      if (keptOnly && !item.kept) return false
      if (q && !`${item.title} ${item.summary ?? ''}`.toLowerCase().includes(q)) return false
      return item.companies.some((c) => {
        const watched = bySymbol.get(c.symbol)
        if (!watched) return false
        if (symbol && c.symbol !== symbol) return false
        if (status && watched.status !== status) return false
        if (market && watched.company.market !== market) return false
        if (item.kind === 'FILING' || keptOnly) return true
        if ((c.relevance ?? 0) < minRelevance) return false
        return includeOffTopic || (c.aiRelevance !== 'MENTION' && c.aiRelevance !== 'UNRELATED')
      })
    }
    const all = this.feed.filter(matches)
    const items = all.slice(offset, offset + limit)
    const next = offset + limit < all.length ? btoa(String(offset + limit)) : null
    return { items, nextCursor: next }
  }

  private portfolio(empty: boolean, partial: boolean): Portfolio {
    const quotes = buildQuotes(this.now)
    const owned = empty ? [] : this.watchlist.filter((w) => w.status === 'OWNED' && w.shares)
    const holdings: Holding[] = owned.map((w) => {
      const c = w.company
      const quote = partial && c.symbol === 'LLOY.L' ? undefined : quotes[c.symbol]
      const shares = w.shares!
      const uk = c.market === 'UK'
      const currency = uk ? 'GBP' : 'USD'
      // Price per share in the listing's major currency (pounds for London).
      const major = quote ? (uk ? quote.price / 100 : quote.price) : null
      const value = major === null ? null : round(shares * major)
      // Cost per share in pounds and in the listing currency.
      const basis = w.costBasis
      const costGbpPerShare =
        basis === null
          ? null
          : w.costBasisCurrency === 'GBX'
            ? basis / 100
            : w.costBasisCurrency === 'USD'
              ? basis / GBP_USD
              : basis
      const costGbp = costGbpPerShare === null ? null : round(shares * costGbpPerShare)
      const cost =
        costGbp === null
          ? null
          : uk
            ? costGbp
            : w.costBasisCurrency === 'USD'
              ? round(shares * basis!)
              : round(costGbp * GBP_USD)
      const valueGbp = value === null ? null : uk ? value : round(value / GBP_USD)
      const gain = value !== null && cost !== null ? round(value - cost) : null
      const gainGbp = valueGbp !== null && costGbp !== null ? round(valueGbp - costGbp) : null
      return {
        symbol: c.symbol,
        name: c.name,
        market: c.market,
        assetType: c.assetType,
        shares,
        price: quote?.price ?? null,
        priceCurrency: quote?.currency ?? null,
        dayChangePercent: quote?.changePercent ?? null,
        currency,
        value,
        cost,
        gain,
        gainPercent: gain !== null && cost ? +((gain / cost) * 100).toFixed(2) : null,
        valueGbp,
        costGbp,
        gainGbp,
      }
    })
    const complete = holdings.every((h) => h.valueGbp !== null && h.costGbp !== null)
    const sum = (pick: (h: Holding) => number | null) => round(holdings.reduce((t, h) => t + (pick(h) ?? 0), 0))
    const counted = holdings.filter((h) => h.valueGbp !== null && h.costGbp !== null)
    const countedCost = counted.reduce((t, h) => t + h.costGbp!, 0)
    const countedGain = counted.reduce((t, h) => t + h.gainGbp!, 0)
    return {
      holdings,
      totals: {
        valueGbp: sum((h) => h.valueGbp),
        costGbp: sum((h) => h.costGbp),
        gainGbp: round(countedGain),
        gainPercent: countedCost ? +((countedGain / countedCost) * 100).toFixed(2) : null,
        complete,
      },
      fxDate: holdings.length ? londonAt(this.now, FX_DATE_DAYS_AGO, 12).toISOString().slice(0, 10) : null,
      // The partial scenario's missing price is one the server could not find, not one still loading.
      pricesPending: false,
    }
  }

  private runProvider(name: string): MockResponse {
    const provider = this.providers.find((p) => p.name === name)
    if (!provider) return problem(400, `Unknown provider: ${name}`)
    provider.pausedUntil = null
    const finishedAt = mockNow()
    provider.lastRun = {
      provider: name,
      startedAt: iso(minutesAgo(finishedAt, 0.5)),
      finishedAt: iso(finishedAt),
      targets: provider.kind === 'FEED_NEWS' ? 6 : this.watchlist.length,
      fetched: 24,
      created: 0,
      duplicates: 22,
      irrelevant: 2,
      blocked: 0,
      failures: 0,
    }
    this.cursors = this.cursors.map((c) =>
      c.provider === name
        ? { ...c, lastError: null, lastFetchedAt: iso(finishedAt), lastSuccessAt: iso(finishedAt) }
        : c,
    )
    return json({ provider: name, status: 'started' }, 202)
  }

  private summaries(): SummaryStatus {
    return {
      enabled: this.ai.filingSummaries,
      configured: true,
      model: 'claude-haiku-5-5',
      pending: 1,
      done: 42,
      skipped: 6,
      failed: 0,
      lastError: null,
      pausedUntil: null,
      today: {
        filings: 9,
        filingCap: 100,
        inputTokens: 31_400,
        outputTokens: 1_150,
        tokenCap: 500_000,
        estimatedCostUsd: 0.0037,
      },
    }
  }

  private triage(): TriageStatus {
    return {
      enabled: this.ai.newsTriage,
      configured: true,
      model: 'claude-haiku-5-5',
      pending: 7,
      lastError: null,
      pausedUntil: null,
      today: {
        calls: 58,
        articles: 412,
        inputTokens: 96_300,
        outputTokens: 11_800,
        tokenCap: 600_000,
        estimatedCostUsd: 0.0155,
      },
    }
  }

  private storage(): Storage {
    const news = this.feed.filter((f) => f.kind === 'NEWS')
    const oldest = news.reduce<string | null>((min, f) => (!min || f.publishedAt < min ? f.publishedAt : min), null)
    const cutoff = londonAt(this.now, 183, 3, 30)
    return {
      articles: news.length,
      keptArticles: news.filter((f) => f.kept).length,
      filings: this.feed.length - news.length,
      oldestArticle: oldest,
      blockedArticlesStored: news.filter((f) => this.isBlocked(f)).length,
      retention: {
        months: 6,
        cutoff: iso(cutoff),
        lastRun: { at: iso(londonAt(this.now, 0, 3, 30)), cutoff: iso(cutoff), deleted: 17 },
      },
    }
  }
}

function round(n: number): number {
  return Math.round(n * 100) / 100
}

/** T212's ticker for an app symbol: VOD.L -> VODl_EQ, AAPL -> AAPL_US_EQ. */
function t212Ticker(symbol: string): string {
  return symbol.endsWith('.L') ? `${symbol.slice(0, -2).replace('-', '_')}l_EQ` : `${symbol.replace('-', '_')}_US_EQ`
}

function summariseDividends(all: BrokerDividend[], now: Date): DividendSummary[] {
  if (all.length === 0) return []
  const yearAgo = now.getTime() - 365 * 86_400_000
  const sum = (list: BrokerDividend[]) => Math.round(list.reduce((s, d) => s + d.amount, 0) * 100) / 100
  const groupBy = <K>(key: (d: BrokerDividend) => K) => {
    const groups = new Map<K, BrokerDividend[]>()
    for (const d of all) groups.set(key(d), [...(groups.get(key(d)) ?? []), d])
    return groups
  }
  const years = [...groupBy((d) => new Date(d.paidOn).getFullYear())].sort(([a], [b]) => b - a)
  const companies = [...groupBy((d) => d.symbol ?? d.ticker).values()]
  return [
    {
      currency: 'GBP',
      total: sum(all),
      last12Months: sum(all.filter((d) => new Date(d.paidOn).getTime() > yearAgo)),
      byYear: years.map(([year, list]) => ({ year, amount: sum(list), payments: list.length })),
      byCompany: companies
        .map((list) => {
          const latest = [...list].sort((a, b) => b.paidOn.localeCompare(a.paidOn))[0]
          return {
            symbol: latest.symbol,
            name: latest.name,
            ticker: latest.ticker,
            amount: sum(list),
            payments: list.length,
            lastPaidOn: latest.paidOn,
          }
        })
        .sort((a, b) => b.amount - a.amount),
    },
  ]
}
