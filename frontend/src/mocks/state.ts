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
  Trading212Status,
  BrokerDividend,
  BrokerOrder,
  DividendSummary,
  EmailSettings,
  EmailSettingsInput,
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
import { iso, londonAt, minutesAgo } from './time.ts'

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
    lastSentOn: new Date().toISOString().slice(0, 10),
    lastAttemptAt: null,
    lastError: null,
  }
}
/** The .env default password: signs in only until a permanent password is chosen (first-run mode). */
export const MOCK_DEFAULT_PASSWORD = 'default-password'
/** The permanent password in signed-in and signed-out modes. */
export const MOCK_PASSWORD = 'mock-password'
const MAX_FAILED_LOGINS = 5

export class MockApi {
  private now = new Date()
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

  constructor(auth: AuthMode = 'signed-in') {
    this.reset(auth)
  }

  /** Back to the starting data, with fresh times. */
  reset(auth: AuthMode) {
    this.now = new Date()
    this.watchlist = buildWatchlist(this.now)
    this.feed = buildFeed(this.now)
    this.blocked = buildBlocked(this.now)
    this.providers = buildProviders(this.now)
    this.cursors = buildCursors(this.now)
    this.failedLogins = 0
    this.email = buildEmailSettings()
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
      if ((change.newPassword ?? '').length < 10) return problem(400, 'The new password must be at least 10 characters.')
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
      return json(empty ? { ...this.email, mailConfigured: false, from: null, lastSentOn: null } : this.email)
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
      if (assetType !== 'STOCK' && assetType !== 'ETF' && assetType !== 'FUND') return problem(400, 'Invalid asset type')
      company.assetType = assetType
      return json(company)
    }

    if (route === 'GET /api/quotes') {
      const all = buildQuotes(this.now)
      const wanted = (params.get('symbols') ?? '').split(',').map((s) => s.trim().toUpperCase())
      return json(Object.fromEntries(wanted.filter((s) => all[s]).map((s) => [s, all[s]])))
    }
    if (route === 'GET /api/portfolio') return json(this.portfolio(empty, scenario.data === 'partial'))
    if (route === 'GET /api/market/indices') return json(empty ? [] : buildIndices(new Date()))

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
      this.brokerSyncedAt = new Date().toISOString()
      return json({ status: 'started' }, 202)
    }

    if (route === 'GET /api/portfolio/history') {
      const from = params.get('from')
      return json(empty ? [] : buildHistory(this.now).filter((p) => !from || p.date >= from))
    }
    if (route === 'GET /api/portfolio/contributions') {
      return json(empty ? { netContributed: 0, averageMonthly: null, firstDeposit: null, movements: [] } : buildContributions(this.now))
    }
    if (route === 'GET /api/portfolio/history/status') return json(buildSnapshotStatus(this.now, empty))
    if (route === 'POST /api/portfolio/history/snapshot') {
      return json({ asOf: new Date().toISOString().slice(0, 10), at: new Date().toISOString(), saved: ['ISA'], skipped: [] })
    }

    if (route === 'GET /api/admin/ingest/status') return json({ providers: this.providers, cursors: this.cursors })
    if (route === 'POST /api/admin/ingest/run') return this.runProvider(params.get('provider') ?? '')
    if (route === 'GET /api/admin/storage') return json(this.storage())
    if (route === 'GET /api/admin/blocked-publishers') return json(this.blocked)
    if (route === 'POST /api/admin/blocked-publishers') {
      const name = String((body as { name?: string })?.name ?? '').trim()
      if (!name) return problem(400, 'A publisher name is required.')
      const existing = this.blocked.find((b) => b.name.toLowerCase() === name.toLowerCase())
      if (existing) return json(existing, 201)
      const added = { id: this.nextBlockedId++, name, blockedAt: new Date().toISOString() }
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
    if (input.enabled && !recipient) return problem(400, 'Add a recipient to turn the daily email on.')
    this.email = { ...this.email, enabled: input.enabled, recipient, sendTime: input.sendTime }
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
      addedAt: new Date().toISOString(),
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
      return problem(409, `${item.company.symbol} is synced from Trading 212: its status, shares and cost can't be edited here`)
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
          transactions: { lastSyncedAt: this.brokerSyncedAt, lastError: null, count: empty ? 0 : buildMovements(this.now).length },
          figures: {
            currency: 'GBP',
            totalValue: empty ? 0 : 38_516.17,
            cashAvailable: empty ? 0 : 1_204.66,
            cashInPies: 0,
            cashReserved: 0,
            investedValue: empty ? 0 : 37_311.51,
            investedCost: empty ? 0 : 33_303.2,
            realisedProfitLoss: empty ? 0 : 812.4,
            unrealisedProfitLoss: empty ? 0 : 4_008.31,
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
          account: 'ISA', symbol: w.company.symbol, name: w.company.name, ticker: t212Ticker(w.company.symbol),
          side: 'BUY', orderType: 'MARKET', quantity: w.shares!, price: w.costBasis, priceCurrency: w.costBasisCurrency,
          filledAt: w.addedAt, netValue: Math.round(value * 100) / 100, walletCurrency: 'GBP', realisedProfitLoss: null,
          fees: w.company.market === 'UK' ? Math.round(value * 0.5) / 100 : null,
        }
      })
    orders.push({
      account: 'ISA', symbol: 'LLOY.L', name: 'Lloyds Banking Group plc', ticker: 'LLOYl_EQ', side: 'SELL',
      orderType: 'LIMIT', quantity: 3000, price: 58.1, priceCurrency: 'GBX', filledAt: iso(londonAt(this.now, 90, 10, 2)),
      netValue: 1743, walletCurrency: 'GBP', realisedProfitLoss: 171, fees: null,
    })
    return orders.sort((a, b) => b.filledAt.localeCompare(a.filledAt))
  }

  private brokerDividends(): BrokerDividend[] {
    const paid = (symbol: string, name: string, daysAgo: number, perShare: number, shares: number): BrokerDividend => ({
      account: 'ISA', symbol, name, ticker: t212Ticker(symbol), amount: Math.round(perShare * shares) / 100,
      currency: 'GBP', grossPerShare: perShare, tickerCurrency: 'GBX', quantity: shares,
      paidOn: iso(londonAt(this.now, daysAgo, 9, 0)),
    })
    return [
      paid('VOD.L', 'Vodafone Group Plc', 20, 2.25, 4200),
      paid('LLOY.L', 'Lloyds Banking Group plc', 75, 1.06, 12000),
      paid('VOD.L', 'Vodafone Group Plc', 190, 2.25, 4200),
      paid('AZN.L', 'AstraZeneca PLC', 110, 196.0, 40),
      paid('LLOY.L', 'Lloyds Banking Group plc', 260, 2.11, 12000),
      paid('VOD.L', 'Vodafone Group Plc', 380, 4.5, 4200),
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
        return item.kind === 'FILING' || keptOnly || (c.relevance ?? 0) >= minRelevance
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
        basis === null ? null : w.costBasisCurrency === 'GBX' ? basis / 100 : w.costBasisCurrency === 'USD' ? basis / GBP_USD : basis
      const costGbp = costGbpPerShare === null ? null : round(shares * costGbpPerShare)
      const cost = costGbp === null ? null : uk ? costGbp : w.costBasisCurrency === 'USD' ? round(shares * basis!) : round(costGbp * GBP_USD)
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
    const finishedAt = new Date()
    provider.lastRun = {
      provider: name,
      startedAt: iso(minutesAgo(finishedAt, 0.5)),
      finishedAt: iso(finishedAt),
      targets: provider.kind === 'FEED_NEWS' ? 6 : this.watchlist.length,
      fetched: 24, created: 0, duplicates: 22, irrelevant: 2, blocked: 0, failures: 0,
    }
    this.cursors = this.cursors.map((c) =>
      c.provider === name ? { ...c, lastError: null, lastFetchedAt: iso(finishedAt), lastSuccessAt: iso(finishedAt) } : c,
    )
    return json({ provider: name, status: 'started' }, 202)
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
  const groupBy = <K,>(key: (d: BrokerDividend) => K) => {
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
            symbol: latest.symbol, name: latest.name, ticker: latest.ticker, amount: sum(list),
            payments: list.length, lastPaidOn: latest.paidOn,
          }
        })
        .sort((a, b) => b.amount - a.amount),
    },
  ]
}
