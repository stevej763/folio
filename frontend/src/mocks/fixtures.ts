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
    symbol: 'VOD.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Vodafone Group Public Limited Company',
    lei: '213800TB53ELEUKM7Q61',
    companiesHouseNumber: '01833679',
    cik: null,
    industry: 'Telecommunications',
    logoUrl: logo('VOD.L'),
    aliases: ['Vodafone Group', 'Vodafone'],
    price: 74.36,
    prevClose: 71.72,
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
    symbol: 'BT-A.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'BT Group plc',
    lei: '213800LRO7NS5CYQMN21',
    companiesHouseNumber: '04190816',
    cik: null,
    industry: 'Telecommunications',
    logoUrl: null,
    aliases: ['BT Group', 'BT', 'Openreach'],
    price: 186.45,
    prevClose: 186.45,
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
    // AIM, Jersey-incorporated: no Companies House number, and (in this mock) no LEI found.
    symbol: 'BOO.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange (AIM)',
    name: 'boohoo group plc',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: 'Internet Retail',
    logoUrl: null,
    aliases: ['boohoo'],
    price: 31.2,
    prevClose: 32.05,
  },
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
  // In the search catalogue only (not on the watchlist to start with).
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
  {
    symbol: 'ISF.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'iShares Core FTSE 100 UCITS ETF',
    lei: null,
    companiesHouseNumber: null,
    cik: null,
    industry: null,
    logoUrl: null,
    aliases: [],
    price: 884.2,
    prevClose: 879.6,
    assetType: 'ETF',
  },
  {
    // An investment trust: Yahoo calls it a share, so the user has marked it as a fund.
    symbol: 'SMT.L',
    market: 'UK',
    exchangeMic: 'XLON',
    exchangeName: 'London Stock Exchange',
    name: 'Scottish Mortgage Investment Trust PLC',
    lei: '213800G37DCS3Q9IJM38',
    companiesHouseNumber: 'SC007058',
    cik: null,
    industry: null,
    logoUrl: null,
    aliases: ['Scottish Mortgage'],
    price: 1046,
    prevClose: 1052.5,
    assetType: 'FUND',
  },
]

export const COMPANIES: Company[] = SEEDS.map(({ price: _price, prevClose: _prev, ...seed }, i) => ({
  ...seed,
  assetType: seed.assetType ?? 'STOCK',
  id: i + 1,
  baseSymbol: seed.symbol.replace(/\.L$/, ''),
  country: seed.market === 'UK' ? (seed.symbol === 'BOO.L' ? 'JE' : 'GB') : 'US',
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
    item(1, 'VOD.L', 'OWNED', 5000, 71.2, 'GBX', 'Dividend rebased; watch H1 cash flow', 410),
    item(2, 'LLOY.L', 'OWNED', 13010, 52.4, 'GBX', null, 380),
    item(3, 'RR.L', 'OWNED', 800, 3.85, 'GBP', 'Bought on the 2023 turnaround', 640),
    item(4, 'AZN.L', 'OWNED', 45, 104.2, 'GBP', null, 210),
    item(5, 'AAPL', 'OWNED', 35, 182.5, 'USD', 'ISA', 520),
    item(6, 'BT-A.L', 'WATCHING', null, null, null, 'Openreach fibre build: wait for FY results', 60),
    item(7, 'BOO.L', 'WATCHING', null, null, null, null, 30),
    item(8, 'MSFT', 'WATCHING', null, null, null, null, 12),
    item(9, 'ISF.L', 'OWNED', 450, 812, 'GBX', null, 300),
    item(10, 'SMT.L', 'OWNED', 350, 980, 'GBX', null, 450),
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
      symbol: 'VOD.L',
      source: 'RNS',
      filingType: 'Half-year Report',
      category: 'Financial Results',
      title: 'Half-year results for the six months ended 30 September 2026',
      aiSummary:
        'Group revenue rose 2.0% to €19.4bn and adjusted EBITDAaL grew 6.8% to €5.7bn, with Germany returning to service revenue growth in the second quarter while the UK and Africa stayed ahead of plan. Full-year guidance is now at the upper end of the previous ranges, the interim dividend is 2.25 eurocents a share, payable on 5 February 2027, and the €500m buyback continues.',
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
      symbol: 'BT-A.L',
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
      symbol: 'VOD.L',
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
      symbol: 'BT-A.L',
      source: 'RNS',
      filingType: 'Notice of Results',
      category: 'Other',
      title: 'Notice of Half Year Results',
    },
    {
      at: day(1, 15, 2),
      symbol: 'VOD.L',
      source: 'RNS',
      filingType: 'Transaction in Own Shares',
      category: 'Corporate actions',
      title: 'Transaction in Own Shares',
      noisy: true,
    },
    {
      at: day(1, 11, 40),
      symbol: 'BT-A.L',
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
      symbols: [['VOD.L', 0.9]],
      source: 'Reuters',
      title: 'Vodafone first-half profit beats forecasts as Germany stabilises',
      summary:
        'Vodafone reported adjusted EBITDAaL ahead of analyst consensus for the six months to September, saying service revenue in Germany, its largest market, returned to growth for the first time in two years.',
      aiRelevance: 'MAIN',
      also: [
        { at: ago(3), source: 'City A.M.', title: 'Vodafone tops forecasts as German business returns to growth' },
        { at: ago(2), source: 'Sky News', title: 'Vodafone says Germany is growing again' },
      ],
    },
    {
      at: ago(18),
      symbols: [['VOD.L', 0.6]],
      source: 'Wisevoter',
      title: 'Vodafone shares climb after broker upgrade',
    },
    {
      at: ago(31),
      symbols: [['LLOY.L', 0.9]],
      source: 'Bloomberg',
      title: 'Lloyds keeps guidance as motor finance provision weighs on third quarter',
      summary:
        'The lender held its 2026 targets for net interest income and return on tangible equity, while setting aside a further sum for potential redress over historical car loan commissions.',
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
      symbols: [['BOO.L', 0.6]],
      source: 'Wisevoter',
      title: 'Boohoo Mountain trail reopens to walkers after winter repairs',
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
        ['VOD.L', 0.6],
      ],
      source: 'This is Money',
      title: 'FTSE 100 live: Vodafone and Lloyds lead blue chips higher after results',
      summary:
        'Markets update: the FTSE 100 opened higher, with Vodafone among the top risers after its half-year results.',
    },
    {
      at: ago(95),
      symbols: [['VOD.L', 0.5]],
      source: 'MarketScreener',
      title: 'Vodafone Group : Half-year results presentation',
    },
    {
      at: ago(130),
      symbols: [['BT-A.L', 0.9]],
      source: 'Sky News',
      title: 'BT weighs sale of stake in Openreach fibre joint venture, sources say',
      summary:
        'BT Group has held early talks with infrastructure investors about selling a minority stake, according to people familiar with the discussions.',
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
    },
    {
      at: ago(320),
      symbols: [['BOO.L', 0.9]],
      source: 'Retail Gazette',
      title: 'boohoo names new chief financial officer as turnaround continues',
    },
    {
      at: ago(410),
      symbols: [['VOD.L', 0.9]],
      source: 'StockInvest.us',
      title: 'VOD.L stock forecast: buy or sell signal?',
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
      symbols: [['VOD.L', 0.9]],
      source: 'The Telegraph',
      title: 'Vodafone Three merger: network upgrade ahead of schedule, says chief executive',
    },
    {
      at: day(2, 13, 15),
      symbols: [['MSFT', 0.9]],
      source: 'Seeking Alpha',
      title: 'Microsoft: Azure growth re-accelerates',
    },
    {
      at: day(2, 8, 40),
      symbols: [['BT-A.L', 0.9]],
      source: 'Financial Times',
      title: 'BT chief executive sets out cost cuts at investor day',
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
      symbols: [['VOD.L', 0.9]],
      source: 'Morningstar UK',
      title: 'Vodafone: fair value estimate unchanged ahead of results',
    },
    {
      at: day(5, 16, 0),
      symbols: [['RR.L', 0.9]],
      source: 'The Times',
      title: 'Rolls-Royce engine durability fix reaches airlines early',
    },
    {
      at: day(6, 11, 30),
      symbols: [['BOO.L', 0.9]],
      source: 'Reuters',
      title: 'boohoo shareholders back board at general meeting',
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
      symbols: [['VOD.L', 0.9]],
      source: 'Reuters',
      title: 'Vodafone sells remaining stake in Indian venture',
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
      symbols: [['BT-A.L', 0.9]],
      source: 'The Guardian',
      title: 'Openreach passes 20m premises with full fibre',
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
        symbols: [['VOD.L', 0.9]],
        source: 'Reuters',
        title: 'Vodafone shares extend gains after results; analysts lift targets',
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
        symbols: [['BT-A.L', 0.9]],
        source: 'Sky News',
        title: 'BT shares rise on report of Openreach stake talks',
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
    ok('yahoo-rss', 'VOD.L', 4),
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
      symbol: 'VOD.L',
      lastFetchedAt: ago(2),
      lastSuccessAt: ago(32),
      lastError: 'HTTP 503 Service Unavailable',
    },
    ok('fca-rns', 'LLOY.L', 2),
    ok('sec', 'AAPL', 9),
    ok('uk-feeds', null, 6),
  ]
}
