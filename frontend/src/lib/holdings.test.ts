import { describe, expect, it } from 'vitest'
import type { AssetType, Holding, Market, WatchlistItem } from '../api/types'
import {
  assetGroup,
  compactGain,
  filterHoldings,
  filterWatchlist,
  groupHoldings,
  isFiltering,
  NO_FILTER,
  subtotal,
  weight,
} from './holdings'

const holding = (
  symbol: string,
  assetType: AssetType | null,
  valueGbp: number | null,
  costGbp: number | null,
  market: Market = 'UK',
): Holding => ({
  symbol,
  name: `${symbol} plc`,
  market,
  assetType,
  shares: 1,
  price: null,
  priceCurrency: null,
  dayChangePercent: null,
  currency: 'GBP',
  value: valueGbp,
  cost: costGbp,
  gain: null,
  gainPercent: null,
  valueGbp,
  costGbp,
  gainGbp: null,
})

describe('assetGroup', () => {
  it('puts ETFs and funds together, and unclassified listings with stocks', () => {
    expect(assetGroup('ETF')).toBe('FUND')
    expect(assetGroup('FUND')).toBe('FUND')
    expect(assetGroup('STOCK')).toBe('STOCK')
    expect(assetGroup(null)).toBe('STOCK')
  })
})

describe('filterHoldings', () => {
  const all = [holding('VOD.L', 'STOCK', 1, 1), holding('ISF.L', 'ETF', 1, 1), holding('AAPL', null, 1, 1, 'US')]

  it('keeps everything with no filter', () => {
    expect(isFiltering(NO_FILTER)).toBe(false)
    expect(filterHoldings(all, NO_FILTER)).toHaveLength(3)
  })

  it('filters by type, market and text in the symbol or name, ignoring case', () => {
    expect(filterHoldings(all, { ...NO_FILTER, type: 'FUND' }).map((h) => h.symbol)).toEqual(['ISF.L'])
    expect(filterHoldings(all, { ...NO_FILTER, type: 'STOCK' }).map((h) => h.symbol)).toEqual(['VOD.L', 'AAPL'])
    expect(filterHoldings(all, { ...NO_FILTER, market: 'US' }).map((h) => h.symbol)).toEqual(['AAPL'])
    expect(filterHoldings(all, { ...NO_FILTER, q: ' vod ' }).map((h) => h.symbol)).toEqual(['VOD.L'])
    expect(filterHoldings(all, { ...NO_FILTER, q: 'PLC', market: 'UK' })).toHaveLength(2)
    expect(isFiltering({ ...NO_FILTER, q: '  ' })).toBe(false)
  })
})

describe('filterWatchlist', () => {
  const item = (symbol: string, status: WatchlistItem['status'], assetType: AssetType | null) =>
    ({ status, company: { symbol, name: symbol, market: 'UK', assetType } }) as WatchlistItem

  it('also filters by status', () => {
    const items = [item('VOD.L', 'OWNED', 'STOCK'), item('BT-A.L', 'WATCHING', 'STOCK'), item('ISF.L', 'OWNED', 'ETF')]
    expect(filterWatchlist(items, { ...NO_FILTER, status: 'OWNED' }).map((i) => i.company.symbol)).toEqual([
      'VOD.L',
      'ISF.L',
    ])
    expect(filterWatchlist(items, { ...NO_FILTER, status: 'OWNED', type: 'STOCK' })).toHaveLength(1)
  })
})

describe('subtotal', () => {
  it('adds up value and cost and works out the gain', () => {
    const s = subtotal([holding('A', 'STOCK', 110.1, 100), holding('B', 'STOCK', 55, 50)])
    expect(s).toEqual({ valueGbp: 165.1, costGbp: 150, gainGbp: 15.1, gainPercent: 10.07, complete: true })
  })

  it('has no gain % when a value or cost is missing', () => {
    const s = subtotal([holding('A', 'STOCK', 110, 100), holding('B', 'STOCK', null, 50)])
    expect(s.complete).toBe(false)
    expect(s.gainPercent).toBeNull()
    expect(s.valueGbp).toBe(110)
  })
})

describe('groupHoldings', () => {
  it('lists stocks first, then ETFs & funds, leaving out an empty group', () => {
    const groups = groupHoldings([
      holding('ISF.L', 'ETF', 10, 8),
      holding('VOD.L', null, 5, 4),
      holding('SMT.L', 'FUND', 2, 2),
    ])
    expect(groups.map((g) => [g.label, g.rows.map((h) => h.symbol)])).toEqual([
      ['Stocks', ['VOD.L']],
      ['ETFs & funds', ['ISF.L', 'SMT.L']],
    ])
    expect(groups[1].subtotal.valueGbp).toBe(12)
    expect(groupHoldings([holding('VOD.L', 'STOCK', 1, 1)]).map((g) => g.group)).toEqual(['STOCK'])
  })
})

describe('weight', () => {
  it("is a value's percentage of the whole portfolio, or null when either is missing", () => {
    expect(weight(250, 1000)).toBe(25)
    expect(weight(null, 1000)).toBeNull()
    expect(weight(250, null)).toBeNull()
    expect(weight(250, 0)).toBeNull()
  })
})

describe('compactGain', () => {
  it('shows pence and one decimal place when that fits', () => {
    expect(compactGain(132.72, 4.44)).toBe('+£132.72 · +4.4%')
    expect(compactGain(-3.1, -0.52)).toBe('−£3.10 · −0.5%')
  })

  it('drops to whole pounds and whole percent when the full figure is too long', () => {
    expect(compactGain(4534.12, 181.2)).toBe('+£4,534 · +181%')
    expect(compactGain(-3086.4, -49.08)).toBe('−£3,086 · −49%')
  })

  it('copes with a missing gain or percentage', () => {
    expect(compactGain(null, 4)).toBe('–')
    expect(compactGain(12.5, null)).toBe('+£12.50')
  })
})
