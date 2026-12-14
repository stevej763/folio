import { describe, expect, it } from 'vitest'
import { projectAtRate, projectMonteCarlo, projectScenarios, type ProjectionInputs } from './projection'

const base: ProjectionInputs = {
  startValue: 10_000,
  monthlyContribution: 0,
  years: 10,
  inflation: 0,
  real: false,
  reinvestDividends: true,
  dividendYield: 0,
}

describe('projectAtRate', () => {
  it('compounds a lump sum at the annual rate', () => {
    const path = projectAtRate(base, 7)
    expect(path).toHaveLength(11)
    expect(path[1]).toBeCloseTo(10_700, 6)
    expect(path[10]).toBeCloseTo(10_000 * 1.07 ** 10, 4)
  })

  it('adds monthly contributions at the end of each month', () => {
    // 0% growth: 10 years of £100 a month is £12,000 on top.
    expect(projectAtRate({ ...base, monthlyContribution: 100 }, 0)[10]).toBeCloseTo(22_000, 6)
    // With growth it is worth more than what was paid in.
    expect(projectAtRate({ ...base, monthlyContribution: 100 }, 5)[10]).toBeGreaterThan(22_000)
  })

  it("in today's money, a return equal to inflation keeps a lump sum flat", () => {
    const path = projectAtRate({ ...base, inflation: 3, real: true }, 3)
    expect(path[10]).toBeCloseTo(10_000, 6)
    const nominal = projectAtRate({ ...base, inflation: 3 }, 3)
    expect(nominal[10]).toBeCloseTo(10_000 * 1.03 ** 10, 4)
  })

  it("contributions keep their value in today's money", () => {
    const path = projectAtRate({ ...base, startValue: 0, monthlyContribution: 100, inflation: 2, real: true }, 2)
    expect(path[1]).toBeCloseTo(1_200, 0)
  })

  it('takes the dividend yield out of growth when dividends are not reinvested', () => {
    const path = projectAtRate({ ...base, reinvestDividends: false, dividendYield: 3 }, 7)
    expect(path[1]).toBeCloseTo(10_400, 6)
  })
})

describe('projectScenarios', () => {
  it('orders low, expected and high and tracks what was paid in', () => {
    const points = projectScenarios({ ...base, monthlyContribution: 200 }, { low: 4, expected: 7, high: 10 })
    expect(points[0]).toMatchObject({ year: 0, low: 10_000, expected: 10_000, high: 10_000, contributed: 10_000 })
    const last = points[10]
    expect(last.low).toBeLessThan(last.expected)
    expect(last.expected).toBeLessThan(last.high)
    expect(last.contributed).toBeCloseTo(10_000 + 200 * 120, 6)
  })
})

describe('projectMonteCarlo', () => {
  const options = { expected: 7, volatility: 15, runs: 2_000, seed: 7 }

  it('gives ordered percentiles and is repeatable for a seed', () => {
    const a = projectMonteCarlo(base, options)
    const b = projectMonteCarlo(base, options)
    expect(a).toEqual(b)
    for (const p of a.slice(1)) {
      expect(p.p10).toBeLessThan(p.p50)
      expect(p.p50).toBeLessThan(p.p90)
    }
  })

  it('spreads around the fixed-rate path, median below the mean', () => {
    const last = projectMonteCarlo(base, options)[10]
    const fixed = projectAtRate(base, 7)[10]
    expect(last.p10).toBeLessThan(fixed)
    expect(last.p90).toBeGreaterThan(fixed)
    expect(last.p50).toBeLessThan(fixed)
    expect(last.p50).toBeGreaterThan(fixed * 0.8)
  })

  it('with no volatility matches the fixed-rate path', () => {
    const last = projectMonteCarlo(base, { ...options, volatility: 0, runs: 10 })[10]
    expect(last.p50).toBeCloseTo(projectAtRate(base, 7)[10], 4)
  })
})
