import { describe, expect, it } from 'vitest'
import type { Holding, Portfolio } from '../api/types'
import { signed, summarise } from './summary'

const holding = (valueGbp: number | null, dayChangePercent: number | null): Holding => ({
  symbol: 'X',
  name: 'X',
  market: 'UK',
  assetType: 'STOCK',
  shares: 1,
  price: 1,
  priceCurrency: 'GBX',
  dayChangePercent,
  currency: 'GBP',
  value: valueGbp,
  cost: 1,
  gain: 0,
  gainPercent: 0,
  valueGbp,
  costGbp: 1,
  gainGbp: 0,
})

const portfolio = (holdings: Holding[], complete = true): Portfolio => ({
  holdings,
  totals: { valueGbp: 330, costGbp: 300, gainGbp: 30, gainPercent: 10, complete },
  fxDate: null,
  pricesPending: false,
})

describe('summarise', () => {
  it("works out today's move in pounds from each holding's value and day change", () => {
    // 110 after +10% was 100 (+10); 220 after +10% was 200 (+20): +30 on 300 = +10%.
    const s = summarise(portfolio([holding(110, 10), holding(220, 10)]))
    expect(s.dayChangeGbp).toBe(30)
    expect(s.dayChangePercent).toBeCloseTo(10)
    expect(s.complete).toBe(true)
  })

  it('is partial when a holding has no price or day change', () => {
    const s = summarise(portfolio([holding(110, 10), holding(null, null)]))
    expect(s.dayChangeGbp).toBe(10)
    expect(s.complete).toBe(false)
  })

  it('has no day change when nothing is priced', () => {
    expect(summarise(portfolio([])).dayChangeGbp).toBeNull()
  })
})

describe('signed', () => {
  it('adds a plus to gains and a true minus to losses', () => {
    expect(signed('£12.40', 12.4)).toBe('+£12.40')
    expect(signed('-£3.10', -3.1)).toBe('−£3.10')
    expect(signed('£0.00', 0)).toBe('£0.00')
    expect(signed('–', null)).toBe('–')
  })
})
