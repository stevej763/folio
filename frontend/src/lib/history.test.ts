import { describe, expect, it } from 'vitest'
import type { HistoryPoint } from '../api/types'
import { inRange, rangeStart, rangeStats } from './history'

const point = (date: string, value: number | null, netContributed: number | null): HistoryPoint => ({
  date, value, netContributed, cash: null, investedValue: null, investedCost: null,
})

describe('rangeStart', () => {
  it('counts back whole months, or nothing for all', () => {
    expect(rangeStart('1M', '2026-12-14')).toBe('2026-11-14')
    expect(rangeStart('1Y', '2026-12-14')).toBe('2025-12-14')
    expect(rangeStart('ALL', '2026-12-14')).toBeNull()
  })
})

describe('rangeStats', () => {
  const points = [
    point('2026-11-01', 1_000, 900),
    point('2026-11-15', 1_300, 1_100),
    point('2026-12-01', 1_250, 1_100),
  ]

  it('splits the change into deposits and growth', () => {
    const s = rangeStats(points)!
    expect(s.change).toBe(250)
    expect(s.changePercent).toBeCloseTo(25)
    expect(s.growth).toBe(50)
    expect(s.high.date).toBe('2026-11-15')
    expect(s.low.date).toBe('2026-11-01')
    expect(s.latest.date).toBe('2026-12-01')
  })

  it('has no growth figure without deposit data, and nothing with no values', () => {
    expect(rangeStats([point('2026-11-01', 1, null), point('2026-11-02', 2, null)])!.growth).toBeNull()
    expect(rangeStats([point('2026-11-01', null, 5)])).toBeNull()
  })

  it('filters to the range', () => {
    expect(inRange(points, '1M', '2026-12-14').map((p) => p.date)).toEqual(['2026-11-15', '2026-12-01'])
  })
})
