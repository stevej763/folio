export type Market = 'UK' | 'US'
export type WatchlistStatus = 'OWNED' | 'WATCHING'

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
  company: Company
}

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
}

export type FeedKind = 'NEWS' | 'FILING'

export interface FeedItem {
  key: string
  kind: FeedKind
  id: number
  title: string
  url: string
  source: string | null
  summary: string | null
  publishedAt: string
  companies: { symbol: string; name: string; relevance: number | null }[]
  filingType: string | null
  category: string | null
  noisy: boolean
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
  limit?: number
}
