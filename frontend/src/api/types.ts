export type Market = 'UK' | 'US'
export type WatchlistStatus = 'OWNED' | 'WATCHING'
/** A single share, an ETF, or a fund such as an investment trust (set by hand; Yahoo calls those shares). */
export type AssetType = 'STOCK' | 'ETF' | 'FUND'

export interface Company {
  id: number
  symbol: string
  baseSymbol: string
  market: Market
  exchangeMic: string | null
  exchangeName: string | null
  country: string
  /** Quote currency: GBX (pence) for London, USD for the US. */
  currency: string
  name: string
  lei: string | null
  companiesHouseNumber: string | null
  cik: string | null
  industry: string | null
  logoUrl: string | null
  aliases: string[]
  /** Null until classified; treated as a stock. */
  assetType: AssetType | null
}

export interface WatchlistItem {
  id: number
  status: WatchlistStatus
  shares: number | null
  /** Average price paid per share, in costBasisCurrency. */
  costBasis: number | null
  costBasisCurrency: string | null
  notes: string | null
  addedAt: string
  /** TRADING212 rows are synced: their status, shares and cost can't be edited, only the notes. */
  source: WatchlistSource
  /** When the Trading 212 sync last wrote this row. */
  syncedAt: string | null
  company: Company
}

export type WatchlistSource = 'MANUAL' | 'TRADING212'

export interface WatchlistItemInput {
  status: WatchlistStatus
  shares: number | null
  costBasis: number | null
  costBasisCurrency: string | null
  notes: string | null
}

export interface SearchResult {
  symbol: string
  name: string
  market: Market
  type: string
}

export interface Quote {
  symbol: string
  price: number
  /** As quoted: GBX for London shares. */
  currency: string
  previousClose: number | null
  change: number | null
  changePercent: number | null
  asOf: string | null
  source: string
}

export interface IndexQuote {
  symbol: string
  label: string
  quote: Quote | null
}

export interface Holding {
  symbol: string
  name: string
  market: Market
  assetType: AssetType | null
  shares: number
  price: number | null
  priceCurrency: string | null
  dayChangePercent: number | null
  /** The listing's major currency (GBP for London). */
  currency: string
  value: number | null
  cost: number | null
  gain: number | null
  gainPercent: number | null
  valueGbp: number | null
  costGbp: number | null
  gainGbp: number | null
}

export interface Portfolio {
  holdings: Holding[]
  totals: {
    valueGbp: number
    costGbp: number
    gainGbp: number
    gainPercent: number | null
    complete: boolean
  }
  fxDate: string | null
  /** Some prices are still being fetched; they fill in on a later request. */
  pricesPending: boolean
}

export type FeedKind = 'NEWS' | 'FILING'

/** The AI's judgement of a news item against one company. */
export type AiRelevance = 'MAIN' | 'AFFECTS' | 'MENTION' | 'UNRELATED'

/** Another report of the same story as a feed item. */
export interface FeedMember {
  id: number
  title: string
  url: string
  source: string | null
  publishedAt: string
}

export interface FeedItem {
  key: string
  kind: FeedKind
  id: number
  title: string
  url: string
  source: string | null
  summary: string | null
  /** An AI-written summary of a filing. */
  aiSummary: string | null
  publishedAt: string
  companies: { symbol: string; name: string; relevance: number | null; aiRelevance: AiRelevance | null }[]
  filingType: string | null
  category: string | null
  noisy: boolean
  /** Kept articles are never removed by the 6-month retention clean-up. */
  kept: boolean
  /** Later reports of the same story, oldest first. */
  also: FeedMember[]
  /** The AI has still to rate this news item. */
  aiPending: boolean
}

export interface FeedPage {
  items: FeedItem[]
  nextCursor: string | null
}

export interface FeedFilters {
  status?: WatchlistStatus
  market?: Market
  /** Default (server side) 0.6: the article names the company. 0.5 adds provider-tagged items. */
  minRelevance?: number
  symbol?: string
  include?: 'ALL' | 'NEWS' | 'FILINGS'
  includeNoisy?: boolean
  q?: string
  keptOnly?: boolean
  includeOffTopic?: boolean
  limit?: number
}

export interface RunSummary {
  provider: string
  startedAt: string
  finishedAt: string
  targets: number
  fetched: number
  created: number
  duplicates: number
  irrelevant: number
  blocked: number
  failures: number
}

export interface ProviderInfo {
  name: string
  kind: 'COMPANY_NEWS' | 'FEED_NEWS' | 'FILINGS'
  enabled: boolean
  pausedUntil: string | null
  lastRun: RunSummary | null
}

export interface ProviderCursor {
  provider: string
  symbol: string | null
  lastFetchedAt: string | null
  lastSuccessAt: string | null
  lastError: string | null
}

export interface IngestStatus {
  providers: ProviderInfo[]
  cursors: ProviderCursor[]
}

export interface SummaryStatus {
  enabled: boolean
  /** An API key is set. */
  configured: boolean
  model: string
  pending: number
  done: number
  skipped: number
  failed: number
  lastError: string | null
  /** Set while the API account is out of credit. */
  pausedUntil: string | null
  today: {
    filings: number
    filingCap: number
    inputTokens: number
    outputTokens: number
    tokenCap: number
    estimatedCostUsd: number
  }
}

export interface AiSettings {
  filingSummaries: boolean
  newsTriage: boolean
  /** A Claude API key is set; nothing runs without one. */
  available: boolean
}

export interface TriageStatus {
  enabled: boolean
  /** An API key is set. */
  configured: boolean
  model: string
  /** Article and company links waiting to be judged. */
  pending: number
  lastError: string | null
  /** Set while the API account is out of credit. */
  pausedUntil: string | null
  today: {
    calls: number
    articles: number
    inputTokens: number
    outputTokens: number
    tokenCap: number
    estimatedCostUsd: number
  }
}

export interface Storage {
  articles: number
  keptArticles: number
  filings: number
  oldestArticle: string | null
  blockedArticlesStored: number
  retention: {
    months: number
    cutoff: string
    lastRun: { at: string; cutoff: string; deleted: number } | null
  }
}

export interface BlockedPublisher {
  id: number
  name: string
  blockedAt: string
}

export type BrokerAccount = 'ISA' | 'INVEST'

/** Trading 212's own account figures, in the account's currency. */
export interface AccountFigures {
  currency: string
  totalValue: number | null
  cashAvailable: number | null
  cashInPies: number | null
  cashReserved: number | null
  investedValue: number | null
  investedCost: number | null
  realisedProfitLoss: number | null
  unrealisedProfitLoss: number | null
  asOf: string
}

export interface BrokerAccountStatus {
  account: BrokerAccount
  lastSyncedAt: string | null
  lastAttemptAt: string | null
  lastError: string | null
  positions: number
  figures: AccountFigures | null
  orders: HistoryStatus
  dividends: HistoryStatus
  /** Deposits, withdrawals and other cash movements. */
  transactions: HistoryStatus
}

export interface HistoryStatus {
  lastSyncedAt: string | null
  lastError: string | null
  count: number
}

export interface Trading212Status {
  /** False until a T212 key is set in .env. */
  configured: boolean
  running: boolean
  accounts: BrokerAccountStatus[]
  /** Held instruments that couldn't be matched to a London or US listing. */
  unmapped: { ticker: string; name: string | null; isin: string | null }[]
}

/** A filled Trading 212 order. price is per share in priceCurrency (GBX is pence); money in walletCurrency. */
export interface BrokerOrder {
  account: BrokerAccount
  /** The app's symbol, or null for a listing outside London and the US. */
  symbol: string | null
  name: string | null
  ticker: string
  side: 'BUY' | 'SELL'
  orderType: string | null
  quantity: number
  price: number | null
  priceCurrency: string | null
  filledAt: string
  netValue: number | null
  walletCurrency: string | null
  realisedProfitLoss: number | null
  fees: number | null
}

export interface BrokerDividend {
  account: BrokerAccount
  symbol: string | null
  name: string | null
  ticker: string
  /** What arrived, in currency (the account's). */
  amount: number
  currency: string
  grossPerShare: number | null
  tickerCurrency: string | null
  quantity: number | null
  paidOn: string
}

export interface DividendSummary {
  currency: string
  total: number
  last12Months: number
  byYear: { year: number; amount: number; payments: number }[]
  byCompany: {
    symbol: string | null
    name: string | null
    ticker: string
    amount: number
    payments: number
    lastPaidOn: string
  }[]
}

/** One day of portfolio history, in GBP, from the nightly snapshot. */
export interface HistoryPoint {
  /** yyyy-mm-dd, the London date whose closing prices the values reflect. */
  date: string
  value: number | null
  cash: number | null
  investedValue: number | null
  investedCost: number | null
  /** Deposits less withdrawals by the end of the day; null until cash movements have synced. */
  netContributed: number | null
}

export interface CashMovement {
  date: string
  type: string
  /** GBP: positive paid in, negative taken out. */
  amount: number
  netContributed: number
}

export interface Contributions {
  netContributed: number
  /** Net paid in per month over the last 12 months; null with no deposits. */
  averageMonthly: number | null
  firstDeposit: string | null
  movements: CashMovement[]
}

export interface SnapshotOutcome {
  asOf: string
  at: string
  saved: BrokerAccount[]
  skipped: string[]
}

export interface SnapshotStatus {
  /** The latest day with a snapshot, or null before the first. */
  latest: string | null
  days: number
  lastRun: SnapshotOutcome | null
}

/** The emails Folio sends: the daily update and the weekly, monthly and end-of-year round-ups. */
export type EmailKind = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY'
export type RoundupKind = Exclude<EmailKind, 'DAILY'>

/** A round-up's switch and last scheduled send. */
export interface EmailRoundup {
  kind: RoundupKind
  enabled: boolean
  lastSentOn: string | null
  lastAttemptAt: string | null
  lastError: string | null
}

/**
 * The email settings (GET/PUT /api/settings/email). SMTP itself is set in .env. `enabled` and the `last*`
 * fields are the daily email's; the round-ups share the recipient and send time.
 */
export interface EmailSettings {
  enabled: boolean
  recipient: string | null
  /** London time, HH:mm. */
  sendTime: string
  /** False until SMTP_HOST (and a sender address) are set in .env. */
  mailConfigured: boolean
  from: string | null
  /** London date of the last scheduled email (test sends don't count). */
  lastSentOn: string | null
  lastAttemptAt: string | null
  /** Why the last scheduled send failed; cleared by the next success. */
  lastError: string | null
  /** Weekly, monthly and yearly, in that order. */
  roundups: EmailRoundup[]
  /** Whether the daily, weekly and monthly emails carry an AI "What happened" paragraph. */
  whatHappened: boolean
  /** False without a Claude API key, which the paragraph needs. */
  aiAvailable: boolean
}

export type EmailSettingsInput = Pick<EmailSettings, 'enabled' | 'recipient' | 'sendTime'> & {
  /** Round-ups to switch on or off; kinds left out keep their setting. */
  roundups?: Partial<Record<RoundupKind, boolean>>
  whatHappened?: boolean
}

/** Today's email of one kind as it would be sent (GET /api/settings/email/preview?kind=). */
export interface EmailPreview {
  subject: string
  from: string | null
  to: string | null
  html: string
  text: string
}

export interface BankHoliday {
  day: string
  title: string
}

/** UK bank holidays synced from GOV.UK (GET /api/calendar/holidays/status). */
export interface BankHolidayStatus {
  known: number
  /** The next holiday from today, or null when none is known. */
  next: BankHoliday | null
  /** The last holiday GOV.UK has published so far. */
  knownUntil: string | null
  /** The last sync since the app started; error is set when it failed. */
  lastSync: { at: string; saved: number; error: string | null } | null
}
