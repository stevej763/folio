/**
 * Mock data for `npm run dev:mock`: realistic companies, prices, news and filings for a UK private
 * investor. Times are built relative to the moment the dev server starts, so the 07:00 RNS burst is
 * always "this morning" (or the last weekday morning).
 */
import type {
  BlockedPublisher,
  Company,
  AiRelevance,
  FeedItem,
  IndexQuote,
  ProviderCursor,
  ProviderInfo,
  Quote,
  RunSummary,
  SearchResult,
  WatchlistItem,
} from '../api/types.ts'
import { daysSinceRnsMorning, iso, londonAt, minutesAgo } from './time.ts'

/** GBP/USD used to value US holdings in pounds (also shown in the market strip). */
export const GBP_USD = 1.2958
export const FX_DATE_DAYS_AGO = 1

/** Logo for a mock company: a plain tile served by the mock server, standing in for a provider logo. */
const logo = (symbol: string) => `/__mock/logo/${encodeURIComponent(symbol)}.svg`

type CompanySeed = Omit<Company, 'id' | 'baseSymbol' | 'country' | 'currency' | 'assetType'> & {
  price: number
  prevClose: number
  /** Defaults to STOCK. */
  assetType?: Company['assetType']
}

const SEEDS: CompanySeed[] = [
  {
    symbol: 'RPI.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Raspberry Pi Holdings plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Computer Hardware',
    logoUrl: null,
    aliases: ['Raspberry Pi'],
    price: 402,
    prevClose: 396.5,
  },
  {
    symbol: 'HSBA.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'HSBC Holdings plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Banks',
    logoUrl: logo('HSBA.L'),
    aliases: ['HSBC'],
    price: 1052.4,
    prevClose: 1016.8,
  },
  {
    symbol: 'HSPX.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'HSBC S&P 500 UCITS ETF',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: null,
    logoUrl: null,
    aliases: [],
    price: 5184,
    prevClose: 5203,
    assetType: 'ETF',
  },
  {
    symbol: 'ULVR.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Unilever PLC',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Household Products',
    logoUrl: null,
    aliases: ['Unilever'],
    price: 4612,
    prevClose: 4588,
  },
  {
    symbol: 'SHEL.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Shell plc',
    lei: '21380068P1DRHMJ8KU70',
    companiesHouseNumber: '04366849',
    cik: null,
    industry: 'Oil & Gas',
    logoUrl: null,
    aliases: ['Shell'],
    price: 2688.5,
    prevClose: 2701,
  },
  {
    symbol: 'ITH.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Ithaca Energy plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Oil & Gas',
    logoUrl: null,
    aliases: ['Ithaca Energy', 'Ithaca'],
    price: 168.4,
    prevClose: 170.2,
  },
  {
    symbol: 'RR.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Rolls-Royce Holdings plc',
    lei: '213800EC7997ZBLZJH69',
    companiesHouseNumber: '07524813',
    cik: null,
    industry: 'Aerospace & Defence',
    logoUrl: null,
    aliases: ['Rolls-Royce'],
    price: 1082.5,
    prevClose: 1061.0,
  },
  {
    symbol: 'LLOY.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Lloyds Banking Group plc',
    lei: '549300PPXHEU2JF0AM85',
    companiesHouseNumber: 'SC095000',
    cik: null,
    industry: 'Banks',
    logoUrl: null,
    aliases: ['Lloyds Banking Group', 'Lloyds Bank', 'Lloyds'],
    price: 78.12,
    prevClose: 78.54,
  },
  {
    symbol: 'REL.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'RELX PLC',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Professional Services',
    logoUrl: null,
    aliases: ['RELX'],
    price: 3398,
    prevClose: 3421,
  },
  {
    symbol: 'GSK.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'GSK plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Pharmaceuticals',
    logoUrl: null,
    aliases: ['GSK'],
    price: 1684.5,
    prevClose: 1671,
  },
  {
    symbol: 'PSN.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Persimmon Plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Housebuilding',
    logoUrl: null,
    aliases: ['Persimmon'],
    price: 1246.5,
    prevClose: 1231,
  },
  {
    symbol: 'LGEN.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Legal & General Group Plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Insurance',
    logoUrl: null,
    aliases: ['Legal & General'],
    price: 248.6,
    prevClose: 247.1,
  },
  {
    symbol: 'UKW.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Greencoat UK Wind',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: null,
    logoUrl: null,
    aliases: [],
    price: 112.3,
    prevClose: 113,
    assetType: 'FUND',
  },
  {
    symbol: 'TSCO.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Tesco PLC',
    lei: '2138002P5RNKC5W2JZ46',
    companiesHouseNumber: '00445790',
    cik: null,
    industry: 'Grocery Stores',
    logoUrl: null,
    aliases: ['Tesco'],
    price: 402.1,
    prevClose: 398.6,
  },
  {
    symbol: 'HLN.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Haleon plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Consumer Health',
    logoUrl: null,
    aliases: ['Haleon'],
    price: 371.2,
    prevClose: 368.9,
  },
  {
    symbol: 'NG.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'National Grid plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Utilities',
    logoUrl: null,
    aliases: ['National Grid'],
    price: 1108,
    prevClose: 1108,
  },
  {
    symbol: 'VUAG.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Vanguard S&P 500 UCITS ETF USD Accumulation',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: null,
    logoUrl: null,
    aliases: [],
    price: 9462,
    prevClose: 9495,
    assetType: 'ETF',
  },
  {
    symbol: 'LSEG.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'London Stock Exchange Group plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Capital Markets',
    logoUrl: null,
    aliases: ['London Stock Exchange Group', 'LSEG'],
    price: 9874,
    prevClose: 9812,
  },
  {
    symbol: 'DGE.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Diageo plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Beverages',
    logoUrl: null,
    aliases: ['Diageo'],
    price: 1726,
    prevClose: 1744.5,
  },
  {
    symbol: 'BP.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'BP p.l.c.',
    lei: '213800LH1BZH3DI6G760',
    companiesHouseNumber: '00102498',
    cik: null,
    industry: 'Oil & Gas',
    logoUrl: null,
    aliases: ['BP'],
    price: 412.85,
    prevClose: 409.3,
  },
  {
    symbol: 'RIO.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Rio Tinto Group',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Mining',
    logoUrl: null,
    aliases: ['Rio Tinto'],
    price: 5218,
    prevClose: 5164,
  },
  {
    symbol: 'IGG.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'IG Group Holdings plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Capital Markets',
    logoUrl: null,
    aliases: ['IG Group'],
    price: 1094,
    prevClose: 1087,
  },
  {
    symbol: 'SGE.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'The Sage Group plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Software',
    logoUrl: null,
    aliases: ['Sage Group', 'Sage'],
    price: 1087.5,
    prevClose: 1092,
  },
  {
    symbol: 'EXPN.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Experian plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Professional Services',
    logoUrl: null,
    aliases: ['Experian'],
    price: 3441,
    prevClose: 3418,
  },
  {
    symbol: 'BA.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'BAE Systems plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Aerospace & Defence',
    logoUrl: null,
    aliases: ['BAE Systems', 'BAE'],
    price: 1782,
    prevClose: 1759.5,
  },
  {
    symbol: 'AV.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Aviva plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Insurance',
    logoUrl: null,
    aliases: ['Aviva'],
    price: 651.4,
    prevClose: 648.2,
  },
  {
    symbol: 'BARC.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Barclays PLC',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Banks',
    logoUrl: null,
    aliases: ['Barclays'],
    price: 402.8,
    prevClose: 399.1,
  },
  {
    symbol: 'BNZL.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Bunzl plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Distribution',
    logoUrl: null,
    aliases: ['Bunzl'],
    price: 2236,
    prevClose: 2248,
  },
  {
    symbol: 'CRDA.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Croda International Plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Chemicals',
    logoUrl: null,
    aliases: ['Croda'],
    price: 2741,
    prevClose: 2718,
  },
  {
    symbol: 'AZN.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'AstraZeneca PLC',
    lei: 'PY6ZZQWO2IZFZC3IOL08',
    companiesHouseNumber: '02723534',
    cik: null,
    industry: 'Pharmaceuticals',
    logoUrl: logo('AZN.L'),
    aliases: ['AstraZeneca'],
    price: 11342,
    prevClose: 11410,
  },
  {
    symbol: 'UU.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'United Utilities Group PLC',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Utilities',
    logoUrl: null,
    aliases: ['United Utilities'],
    price: 1138.5,
    prevClose: 1131,
  },
  {
    symbol: 'NXT.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'NEXT plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Retail',
    logoUrl: null,
    aliases: ['NEXT'],
    price: 12480,
    prevClose: 12365,
  },
  {
    symbol: 'SSE.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'SSE plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Utilities',
    logoUrl: null,
    aliases: ['SSE'],
    price: 2184,
    prevClose: 2163,
  },
  // US shares, so the US views still have something to show.
  {
    symbol: 'AAPL',
    market: 'US',
    exchangeMic: 'XNAS',
    exchangeName: 'NasdaqGS',
    name: 'Apple Inc.',
    lei: null,
    companiesHouseNumber: null,
    cik: '0000320193',
    industry: 'Consumer Electronics',
    logoUrl: logo('AAPL'),
    aliases: ['Apple'],
    price: 268.4,
    prevClose: 270.59,
  },
  {
    symbol: 'MSFT',
    market: 'US',
    exchangeMic: 'XNAS',
    exchangeName: 'NasdaqGS',
    name: 'Microsoft Corporation',
    lei: null,
    companiesHouseNumber: null,
    cik: '0000789019',
    industry: 'Software',
    logoUrl: logo('MSFT'),
    aliases: ['Microsoft'],
    price: 486.15,
    prevClose: 482.9,
  },
  {
    symbol: 'NVDA',
    market: 'US',
    exchangeMic: 'XNAS',
    exchangeName: 'NasdaqGS',
    name: 'NVIDIA Corporation',
    lei: null,
    companiesHouseNumber: null,
    cik: '0001045810',
    industry: 'Semiconductors',
    logoUrl: null,
    aliases: ['Nvidia'],
    price: 182.36,
    prevClose: 179.94,
  },
]

export const COMPANIES: Company[] = SEEDS.map(({ price: _price, prevClose: _prev, ...seed }, i) => ({
  ...seed,
  assetType: seed.assetType ?? 'STOCK',
  id: i + 1,
  baseSymbol: seed.symbol.replace(/\.L$/, ''),
  country: seed.market === 'UK' ? 'GB' : 'US',
  currency: seed.market === 'UK' ? 'GBX' : 'USD',
}))

export function findCompany(symbol: string): Company | undefined {
  return COMPANIES.find((c) => c.symbol === symbol.toUpperCase())
}

export function searchCatalogue(q: string): SearchResult[] {
  const needle = q.trim().toLowerCase()
  return COMPANIES.filter(
    (c) =>
      c.symbol.toLowerCase().includes(needle) ||
      c.name.toLowerCase().includes(needle) ||
      c.aliases.some((a) => a.toLowerCase().includes(needle)),
  ).map((c) => ({ symbol: c.symbol, name: c.name, market: c.market, type: 'EQUITY' }))
}

export function buildQuotes(now: Date): Record<string, Quote> {
  const asOf = iso(minutesAgo(now, 1))
  return Object.fromEntries(
    SEEDS.map((s) => {
      const change = +(s.price - s.prevClose).toFixed(4)
      return [
        s.symbol,
        {
          symbol: s.symbol,
          price: s.price,
          currency: s.market === 'UK' ? 'GBX' : 'USD',
          previousClose: s.prevClose,
          change,
          changePercent: +((change / s.prevClose) * 100).toFixed(2),
          asOf,
          source: 'yahoo',
        } satisfies Quote,
      ]
    }),
  )
}

export function buildIndices(now: Date): IndexQuote[] {
  const index = (symbol: string, label: string, price: number, prev: number, currency: string): IndexQuote => {
    const change = +(price - prev).toFixed(4)
    return {
      symbol,
      label,
      quote: {
        symbol,
        price,
        currency,
        previousClose: prev,
        change,
        changePercent: +((change / prev) * 100).toFixed(2),
        asOf: iso(minutesAgo(now, 1)),
        source: 'yahoo',
      },
    }
  }
  return [
    index('^FTSE', 'FTSE 100', 9812.44, 9771.4, 'GBP'),
    index('^FTMC', 'FTSE 250', 22104.18, 22143.9, 'GBP'),
    index('GBPUSD=X', 'GBP/USD', GBP_USD, 1.2951, 'USD'),
    index('^GSPC', 'S&P 500', 6842.1, 6866.13, 'USD'),
  ]
}

/** The starting watchlist: a mix of owned and watched, London and US, cost in pence, pounds and dollars. */
export function buildWatchlist(now: Date): WatchlistItem[] {
  const item = (
    id: number,
    symbol: string,
    status: WatchlistItem['status'],
    shares: number | null,
    costBasis: number | null,
    costBasisCurrency: string | null,
    notes: string | null,
    addedDaysAgo: number,
  ): WatchlistItem => ({
    id,
    status,
    shares,
    costBasis,
    costBasisCurrency,
    notes,
    addedAt: iso(londonAt(now, addedDaysAgo, 19, 12)),
    // Owned holdings come from Trading 212 in the real app.
    source: status === 'OWNED' ? 'TRADING212' : 'MANUAL',
    syncedAt: status === 'OWNED' ? iso(new Date(now.getTime() - 4 * 60_000)) : null,
    company: findCompany(symbol)!,
  })
  return [
    item(1, 'HSBA.L', 'OWNED', 600, 742, 'GBX', 'Dividend and buyback; watch net interest income', 410),
    item(2, 'LLOY.L', 'OWNED', 13010, 52.4, 'GBX', null, 380),
    item(3, 'RR.L', 'OWNED', 800, 3.85, 'GBP', 'Bought on the 2023 turnaround', 640),
    item(4, 'AZN.L', 'OWNED', 45, 104.2, 'GBP', null, 210),
    item(5, 'AAPL', 'OWNED', 35, 182.5, 'USD', 'ISA', 520),
    item(6, 'VUAG.L', 'OWNED', 42, 8120, 'GBX', null, 300),
    item(7, 'UKW.L', 'OWNED', 2200, 138, 'GBX', null, 450),
    item(8, 'SHEL.L', 'OWNED', 110, 2410, 'GBX', null, 260),
    item(9, 'LGEN.L', 'OWNED', 1500, 231, 'GBX', null, 200),
    item(10, 'TSCO.L', 'OWNED', 600, 318, 'GBX', null, 190),
    item(11, 'NG.L', 'OWNED', 300, 964, 'GBX', null, 170),
    item(12, 'BA.L', 'OWNED', 140, 1240, 'GBX', null, 150),
    item(13, 'RPI.L', 'WATCHING', null, null, null, 'Wait for FY results', 60),
    item(14, 'HSPX.L', 'WATCHING', null, null, null, null, 58),
    item(15, 'ULVR.L', 'WATCHING', null, null, null, null, 56),
    item(16, 'ITH.L', 'WATCHING', null, null, null, null, 54),
    item(17, 'REL.L', 'WATCHING', null, null, null, null, 52),
    item(18, 'GSK.L', 'WATCHING', null, null, null, null, 50),
    item(19, 'PSN.L', 'WATCHING', null, null, null, 'Depends on mortgage rates', 48),
    item(20, 'HLN.L', 'WATCHING', null, null, null, null, 46),
    item(21, 'LSEG.L', 'WATCHING', null, null, null, null, 44),
    item(22, 'DGE.L', 'WATCHING', null, null, null, null, 42),
    item(23, 'BP.L', 'WATCHING', null, null, null, null, 40),
    item(24, 'RIO.L', 'WATCHING', null, null, null, null, 38),
    item(25, 'IGG.L', 'WATCHING', null, null, null, null, 36),
    item(26, 'SGE.L', 'WATCHING', null, null, null, null, 34),
    item(27, 'EXPN.L', 'WATCHING', null, null, null, null, 32),
    item(28, 'AV.L', 'WATCHING', null, null, null, null, 30),
    item(29, 'BARC.L', 'WATCHING', null, null, null, null, 28),
    item(30, 'BNZL.L', 'WATCHING', null, null, null, null, 26),
    item(31, 'CRDA.L', 'WATCHING', null, null, null, null, 24),
    item(32, 'UU.L', 'WATCHING', null, null, null, null, 22),
    item(33, 'NXT.L', 'WATCHING', null, null, null, null, 20),
    item(34, 'SSE.L', 'WATCHING', null, null, null, null, 18),
    item(35, 'MSFT', 'WATCHING', null, null, null, null, 16),
  ]
}

const co = (symbol: string, relevance: number | null = 0.9, aiRelevance: AiRelevance | null = null) => {
  const c = findCompany(symbol)!
  return { symbol: c.symbol, name: c.name, relevance, aiRelevance }
}

interface NewsSeed {
  at: Date
  symbols: [string, number][]
  title: string
  source: string
  summary?: string
  kept?: boolean
  url?: string
  /** The AI's judgement, for every company on the item. */
  aiRelevance?: AiRelevance
  /** Other reports of the same story. */
  also?: { at: Date; source: string; title: string }[]
  /** Too new for the AI to have rated it. */
  aiPending?: boolean
}

interface FilingSeed {
  at: Date
  symbol: string
  source: 'RNS' | 'Companies House' | 'SEC'
  filingType: string
  category: string
  title: string
  noisy?: boolean
  aiSummary?: string
}

let nextNewsId = 1
let nextFilingId = 1

export function newsItem(seed: NewsSeed): FeedItem {
  const id = nextNewsId++
  return {
    key: `article-${id}`,
    kind: 'NEWS',
    id,
    title: seed.title,
    url: seed.url ?? `https://example.com/news/${id}`,
    source: seed.source,
    summary: seed.summary ?? null,
    aiSummary: null,
    publishedAt: iso(seed.at),
    companies: seed.symbols.map(([s, r]) => co(s, r, seed.aiRelevance ?? null)),
    filingType: null,
    category: null,
    noisy: false,
    kept: seed.kept ?? false,
    also: (seed.also ?? []).map((other) => {
      const otherId = nextNewsId++
      return {
        id: otherId,
        title: other.title,
        url: `https://example.com/news/${otherId}`,
        source: other.source,
        publishedAt: iso(other.at),
      }
    }),
    aiPending: seed.aiPending ?? false,
  }
}

export function filingItem(seed: FilingSeed): FeedItem {
  const id = nextFilingId++
  return {
    key: `filing-${id}`,
    kind: 'FILING',
    id,
    title: seed.title,
    url: `https://example.com/filings/${id}`,
    source: seed.source,
    summary: null,
    aiSummary: seed.aiSummary ?? null,
    publishedAt: iso(seed.at),
    companies: [co(seed.symbol, null)],
    filingType: seed.filingType,
    category: seed.category,
    noisy: seed.noisy ?? false,
    kept: false,
    also: [],
    aiPending: false,
  }
}

/** News and filings over the last fortnight, with the 07:00 RNS burst on the latest weekday morning. */
export function buildFeed(now: Date): FeedItem[] {
  nextNewsId = 1
  nextFilingId = 1
  const rns = daysSinceRnsMorning(now)
  const am = (hh: number, mm = 0, back = rns) => londonAt(now, back, hh, mm)
  const ago = (m: number) => minutesAgo(now, m)
  const day = (back: number, hh: number, mm = 0) => londonAt(now, rns + back, hh, mm)

  const filings: FilingSeed[] = [
    // The 07:00 burst.
    {
      at: am(7),
      symbol: 'HSBA.L',
      source: 'RNS',
      filingType: 'Trading Statement',
      category: 'Financial Results',
      title: 'Earnings release for the third quarter of 2026',
      aiSummary:
        'Pre-tax profit rose 6% to $8.9bn in the third quarter, helped by wealth fees in Asia, while net interest income was broadly flat at $8.6bn. Guidance for a mid-teens return on tangible equity is unchanged, the third interim dividend is 10 US cents a share, payable on 18 December 2026, and a further $2bn buyback starts this week.',
    },
    {
      at: am(7),
      symbol: 'LLOY.L',
      source: 'RNS',
      filingType: 'Trading Statement',
      category: 'Financial Results',
      title: 'Q3 2026 Interim Management Statement',
      aiSummary:
        'Underlying profit was £1.9bn in the third quarter and net interest income rose 7%. Guidance for 2026 is reaffirmed.',
    },
    {
      at: am(7),
      symbol: 'RR.L',
      source: 'RNS',
      filingType: 'Director/PDMR Shareholding',
      category: "Directors' Dealings",
      title: 'Director/PDMR Shareholding',
    },
    {
      at: am(7),
      symbol: 'AZN.L',
      source: 'RNS',
      filingType: 'Statement re Trial Results',
      category: 'Other',
      title: 'Phase III trial of investigational lung cancer medicine met primary endpoint',
    },
    {
      at: am(7),
      symbol: 'NG.L',
      source: 'RNS',
      filingType: 'Transaction in Own Shares',
      category: 'Corporate actions',
      title: 'Transaction in Own Shares',
      noisy: true,
    },
    {
      at: am(7),
      symbol: 'LLOY.L',
      source: 'RNS',
      filingType: 'Transaction in Own Shares',
      category: 'Corporate actions',
      title: 'Transaction in Own Shares',
      noisy: true,
    },
    {
      at: am(7),
      symbol: 'HSBA.L',
      source: 'RNS',
      filingType: 'Total Voting Rights',
      category: 'Corporate actions',
      title: 'Total Voting Rights',
      noisy: true,
    },
    {
      at: am(7, 2),
      symbol: 'RR.L',
      source: 'RNS',
      filingType: 'Holding(s) in Company',
      category: 'Shareholdings',
      title: 'Holding(s) in Company',
    },
    // Earlier days.
    {
      at: day(1, 7),
      symbol: 'NG.L',
      source: 'RNS',
      filingType: 'Notice of Results',
      category: 'Other',
      title: 'Notice of Half Year Results',
    },
    {
      at: day(1, 15, 2),
      symbol: 'HSBA.L',
      source: 'RNS',
      filingType: 'Transaction in Own Shares',
      category: 'Corporate actions',
      title: 'Transaction in Own Shares',
      noisy: true,
    },
    {
      at: day(1, 11, 40),
      symbol: 'NG.L',
      source: 'Companies House',
      filingType: 'CS01',
      category: 'Confirmation statement',
      title: 'Confirmation statement made on 30 November 2026 with no updates',
    },
    {
      at: day(3, 14, 5),
      symbol: 'RR.L',
      source: 'Companies House',
      filingType: 'AP01',
      category: 'Officers',
      title: 'Appointment of Ms Helen Margaret Carter as a director',
    },
    {
      at: day(2, 21, 31),
      symbol: 'AAPL',
      source: 'SEC',
      filingType: '4',
      category: 'Insider transactions',
      title: 'Statement of changes in beneficial ownership of securities',
    },
    {
      at: day(6, 21, 6),
      symbol: 'MSFT',
      source: 'SEC',
      filingType: '8-K',
      category: 'Current report',
      title: 'Current report: Results of Operations and Financial Condition',
    },
    {
      at: day(9, 21, 30),
      symbol: 'AAPL',
      source: 'SEC',
      filingType: '10-K',
      category: 'Annual report',
      title: 'Annual report for the fiscal year ended 26 September 2026',
    },
    {
      at: day(8, 7),
      symbol: 'AZN.L',
      source: 'RNS',
      filingType: 'Director/PDMR Shareholding',
      category: "Directors' Dealings",
      title: 'Director/PDMR Shareholding',
    },
  ]

  const news: NewsSeed[] = [
    {
      at: ago(4),
      symbols: [['HSBA.L', 0.9]],
      source: 'Reuters',
      title: 'HSBC third-quarter profit beats forecasts as Asia wealth fees jump',
      summary:
        'HSBC reported pre-tax profit ahead of analyst consensus for the three months to September and announced a further $2bn share buyback.',
      aiRelevance: 'MAIN',
      also: [
        { at: ago(3), source: 'City A.M.', title: 'HSBC tops forecasts and unveils $2bn buyback' },
        { at: ago(2), source: 'Sky News', title: 'HSBC to hand investors another $2bn as profit rises' },
      ],
    },
    {
      at: ago(18),
      symbols: [['HSBA.L', 0.6]],
      source: 'Wisevoter',
      title: 'HSBC shares climb after broker upgrade',
      aiPending: true,
    },
    {
      at: ago(31),
      symbols: [['LLOY.L', 0.9]],
      source: 'Bloomberg',
      title: 'Lloyds keeps guidance as motor finance provision weighs on third quarter',
      summary:
        'The lender held its 2026 targets for net interest income and return on tangible equity, while setting aside a further sum for potential redress over historical car loan commissions.',
      aiRelevance: 'MAIN',
    },
    { at: ago(47), symbols: [['RR.L', 0.9]], source: 'Proactive Investors', title: 'Rolls-Royce upgraded' },
    {
      at: ago(52),
      symbols: [['LLOY.L', 0.6]],
      source: 'City A.M.',
      title: 'FTSE 100 closes higher as Lloyds, miners and housebuilders rally',
      aiRelevance: 'MENTION',
    },
    {
      at: ago(58),
      symbols: [['PSN.L', 0.6]],
      source: 'Wisevoter',
      title: 'Persimmon harvest festival returns to village hall this weekend',
      aiRelevance: 'UNRELATED',
    },
    {
      at: ago(66),
      symbols: [['AZN.L', 0.9]],
      source: 'Financial Times',
      title:
        'AstraZeneca’s experimental lung cancer drug cuts risk of disease progression by more than a third in late-stage trial, company says ahead of medical congress',
      summary:
        'The Anglo-Swedish drugmaker said the Phase III study met its primary endpoint, and that full results would be presented at a medical meeting next year. Shares were little changed in early trading.',
      kept: true,
    },
    {
      at: ago(80),
      symbols: [
        ['LLOY.L', 0.6],
        ['HSBA.L', 0.6],
      ],
      source: 'This is Money',
      title: 'FTSE 100 live: HSBC and Lloyds lead blue chips higher after results',
      summary:
        'Markets update: the FTSE 100 opened higher, with HSBC among the top risers after its third-quarter results.',
    },
    {
      at: ago(95),
      symbols: [['HSBA.L', 0.5]],
      source: 'MarketScreener',
      title: 'HSBC Holdings : Third-quarter results presentation',
    },
    {
      at: ago(130),
      symbols: [['NG.L', 0.9]],
      source: 'Sky News',
      title: 'National Grid weighs sale of stake in US transmission arm, sources say',
      summary:
        'National Grid has held early talks with infrastructure investors about selling a minority stake, according to people familiar with the discussions.',
      aiRelevance: 'MAIN',
    },
    { at: ago(170), symbols: [['AAPL', 0.9]], source: 'Bloomberg', title: 'Apple unveils new chip' },
    {
      at: ago(205),
      symbols: [['MSFT', 0.9]],
      source: 'Reuters',
      title: 'Microsoft signs multi-year cloud agreement with UK government departments',
      summary: 'The agreement covers cloud and AI services across several Whitehall departments.',
    },
    {
      at: ago(260),
      symbols: [['RR.L', 0.3]],
      source: 'The Guardian',
      title: 'UK manufacturing output rises for third month as aerospace orders pick up',
      summary:
        'Official figures showed factory output growing again, helped by civil aerospace; Rolls-Royce was cited among firms hiring.',
      aiRelevance: 'AFFECTS',
    },
    {
      at: ago(320),
      symbols: [['RPI.L', 0.9]],
      source: 'The Register',
      title: 'Raspberry Pi names new chief financial officer as orders recover',
    },
    {
      at: ago(410),
      symbols: [['HSBA.L', 0.9]],
      source: 'StockInvest.us',
      title: 'HSBA.L stock forecast: buy or sell signal?',
    },
    {
      at: ago(450),
      symbols: [['LLOY.L', 0.9]],
      source: 'Traders Union',
      title: 'Is Lloyds share price a buy right now?',
    },
    {
      at: day(1, 18, 20),
      symbols: [['AAPL', 0.9]],
      source: 'Reuters',
      title: 'Apple supplier signals stronger iPhone orders into the holiday quarter',
    },
    {
      at: day(1, 16, 45),
      symbols: [['AZN.L', 0.9]],
      source: 'Reuters',
      title: 'AstraZeneca to build new manufacturing site in Virginia',
      kept: true,
    },
    {
      at: day(1, 12, 10),
      symbols: [['LLOY.L', 0.9]],
      source: 'Investors’ Chronicle',
      title: 'Lloyds: is the motor finance overhang finally priced in?',
      summary:
        'Our analysis of the provisions so far, and what the regulator’s final rules could mean for the dividend.',
    },
    {
      at: day(1, 9, 30),
      symbols: [['RR.L', 0.9]],
      source: 'Sky News',
      title: 'Rolls-Royce in talks over small modular reactor deal in Czech Republic',
    },
    {
      at: day(2, 17, 5),
      symbols: [['HSBA.L', 0.9]],
      source: 'The Telegraph',
      title: 'HSBC reshuffle ahead of schedule, says chief executive',
    },
    {
      at: day(2, 13, 15),
      symbols: [['MSFT', 0.9]],
      source: 'Seeking Alpha',
      title: 'Microsoft: Azure growth re-accelerates',
    },
    {
      at: day(2, 8, 40),
      symbols: [['NG.L', 0.9]],
      source: 'Financial Times',
      title: 'National Grid chief executive sets out investment plan at investor day',
    },
    {
      at: day(3, 19, 0),
      symbols: [['AAPL', 0.9]],
      source: 'Bloomberg',
      title: 'Apple faces EU decision on App Store rules',
    },
    {
      at: day(3, 10, 25),
      symbols: [['AZN.L', 0.9]],
      source: 'Reuters',
      title: 'AstraZeneca wins US approval for expanded use of cancer drug',
    },
    {
      at: day(4, 14, 50),
      symbols: [['LLOY.L', 0.9]],
      source: 'This is Money',
      title: 'Lloyds to close further 49 branches next year',
    },
    {
      at: day(4, 7, 55),
      symbols: [['HSBA.L', 0.9]],
      source: 'Morningstar UK',
      title: 'HSBC: fair value estimate unchanged ahead of results',
    },
    {
      at: day(5, 16, 0),
      symbols: [['RR.L', 0.9]],
      source: 'The Times',
      title: 'Rolls-Royce engine durability fix reaches airlines early',
    },
    {
      at: day(6, 11, 30),
      symbols: [['RPI.L', 0.9]],
      source: 'Reuters',
      title: 'Raspberry Pi shares rise on industrial demand',
    },
    {
      at: day(6, 9, 5),
      symbols: [['MSFT', 0.9]],
      source: 'The Verge',
      title: 'Microsoft rolls out new Copilot features to Office users',
    },
    { at: day(7, 15, 40), symbols: [['AAPL', 0.9]], source: 'Reuters', title: 'Apple shares slip as China sales fall' },
    {
      at: day(8, 12, 0),
      symbols: [['AZN.L', 0.9]],
      source: 'Financial Times',
      title: 'AstraZeneca chief warns on UK drug pricing',
    },
    {
      at: day(9, 10, 15),
      symbols: [['HSBA.L', 0.9]],
      source: 'Reuters',
      title: 'HSBC completes sale of Argentina business',
    },
    {
      at: day(10, 8, 20),
      symbols: [['LLOY.L', 0.9]],
      source: 'Bloomberg',
      title: 'Lloyds bond sale draws strong demand',
    },
    {
      at: day(11, 17, 35),
      symbols: [['RR.L', 0.9]],
      source: 'Reuters',
      title: 'Rolls-Royce wins widebody engine order from Gulf carrier',
      kept: true,
    },
    {
      at: day(12, 13, 0),
      symbols: [['NG.L', 0.9]],
      source: 'The Guardian',
      title: 'National Grid connects new offshore wind link',
    },
  ]

  return [...filings.map(filingItem), ...news.map(newsItem)].sort(
    (a, b) => new Date(b.publishedAt).getTime() - new Date(a.publishedAt).getTime(),
  )
}

/** Items the live stream pushes, one every 10–20 seconds, in turn. */
export function liveItem(n: number, now: Date): FeedItem {
  const pool: (() => FeedItem)[] = [
    () =>
      newsItem({
        at: now,
        symbols: [['HSBA.L', 0.9]],
        source: 'Reuters',
        title: 'HSBC shares extend gains after results; analysts lift targets',
      }),
    () =>
      filingItem({
        at: now,
        symbol: 'LLOY.L',
        source: 'RNS',
        filingType: 'Director/PDMR Shareholding',
        category: "Directors' Dealings",
        title: 'Director/PDMR Shareholding',
      }),
    () =>
      newsItem({
        at: now,
        symbols: [['AZN.L', 0.9]],
        source: 'Bloomberg',
        title: 'AstraZeneca trial data puts lung cancer franchise back in focus',
      }),
    () =>
      newsItem({
        at: now,
        symbols: [['AAPL', 0.9]],
        source: 'Reuters',
        title: 'Apple shares edge higher in pre-market trading',
      }),
    () =>
      filingItem({
        at: now,
        symbol: 'RR.L',
        source: 'RNS',
        filingType: 'Block listing Interim Review',
        category: 'Other',
        title: 'Block listing Interim Review',
      }),
    () =>
      newsItem({
        at: now,
        symbols: [['NG.L', 0.9]],
        source: 'Sky News',
        title: 'National Grid shares rise on report of stake talks',
      }),
  ]
  return pool[n % pool.length]()
}

export function buildBlocked(now: Date): BlockedPublisher[] {
  return [
    { id: 1, name: 'StockInvest.us', blockedAt: iso(londonAt(now, 40, 20, 15)) },
    { id: 2, name: 'Traders Union', blockedAt: iso(londonAt(now, 12, 8, 2)) },
  ]
}

function runSummary(provider: string, finishedAt: Date, counts: Partial<RunSummary>): RunSummary {
  return {
    provider,
    startedAt: iso(new Date(finishedAt.getTime() - 41_000)),
    finishedAt: iso(finishedAt),
    targets: 8,
    fetched: 0,
    created: 0,
    duplicates: 0,
    irrelevant: 0,
    blocked: 0,
    failures: 0,
    ...counts,
  }
}

/** Sources in every state: OK, Errors, Paused (rate limited), Off (not configured), Waiting for first run. */
export function buildProviders(now: Date): ProviderInfo[] {
  const ago = (m: number) => minutesAgo(now, m)
  return [
    {
      name: 'yahoo-rss',
      kind: 'COMPANY_NEWS',
      enabled: true,
      pausedUntil: null,
      lastRun: runSummary('yahoo-rss', ago(4), {
        fetched: 160,
        created: 3,
        duplicates: 141,
        irrelevant: 14,
        blocked: 2,
      }),
    },
    {
      name: 'google-news',
      kind: 'COMPANY_NEWS',
      enabled: true,
      pausedUntil: iso(new Date(now.getTime() + 25 * 60_000)),
      lastRun: runSummary('google-news', ago(11), {
        fetched: 64,
        created: 1,
        duplicates: 40,
        irrelevant: 20,
        failures: 3,
      }),
    },
    {
      name: 'uk-feeds',
      kind: 'FEED_NEWS',
      enabled: true,
      pausedUntil: null,
      lastRun: runSummary('uk-feeds', ago(6), {
        targets: 6,
        fetched: 312,
        created: 2,
        duplicates: 288,
        irrelevant: 22,
      }),
    },
    {
      name: 'fca-rns',
      kind: 'FILINGS',
      enabled: true,
      pausedUntil: null,
      lastRun: runSummary('fca-rns', ago(2), { targets: 5, fetched: 14, created: 1, duplicates: 13, failures: 1 }),
    },
    {
      name: 'sec',
      kind: 'FILINGS',
      enabled: true,
      pausedUntil: null,
      lastRun: runSummary('sec', ago(9), { targets: 2, fetched: 12, duplicates: 12 }),
    },
    { name: 'companies-house', kind: 'FILINGS', enabled: true, pausedUntil: null, lastRun: null },
    { name: 'marketaux', kind: 'COMPANY_NEWS', enabled: false, pausedUntil: null, lastRun: null },
    { name: 'guardian', kind: 'FEED_NEWS', enabled: false, pausedUntil: null, lastRun: null },
    { name: 'finnhub', kind: 'COMPANY_NEWS', enabled: false, pausedUntil: null, lastRun: null },
  ]
}

export function buildCursors(now: Date): ProviderCursor[] {
  const ago = (m: number) => iso(minutesAgo(now, m))
  const ok = (provider: string, symbol: string | null, m: number): ProviderCursor => ({
    provider,
    symbol,
    lastFetchedAt: ago(m),
    lastSuccessAt: ago(m),
    lastError: null,
  })
  return [
    ok('yahoo-rss', 'HSBA.L', 4),
    ok('yahoo-rss', 'LLOY.L', 4),
    {
      provider: 'google-news',
      symbol: 'AZN.L',
      lastFetchedAt: ago(11),
      lastSuccessAt: ago(70),
      lastError: 'HTTP 429 Too Many Requests',
    },
    {
      provider: 'google-news',
      symbol: 'RR.L',
      lastFetchedAt: ago(11),
      lastSuccessAt: ago(70),
      lastError: 'HTTP 429 Too Many Requests',
    },
    {
      provider: 'google-news',
      symbol: 'MSFT',
      lastFetchedAt: ago(11),
      lastSuccessAt: null,
      lastError: 'Read timed out after 10 seconds',
    },
    {
      provider: 'fca-rns',
      symbol: 'HSBA.L',
      lastFetchedAt: ago(2),
      lastSuccessAt: ago(32),
      lastError: 'HTTP 503 Service Unavailable',
    },
    ok('fca-rns', 'LLOY.L', 2),
    ok('sec', 'AAPL', 9),
    ok('uk-feeds', null, 6),
  ]
}
