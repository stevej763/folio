/**
 * Portfolio projections: compound growth with monthly contributions, as three fixed-rate scenarios or as
 * a Monte Carlo spread. Pure functions; all rates are annual percentages (7 means 7%).
 *
 * Contributions are made at the end of each month and rise with inflation, so in today's money they stay
 * flat. With dividends not reinvested, growth is the return less the dividend yield (the dividends are
 * taken out rather than compounding).
 */

export interface ProjectionInputs {
  /** What the portfolio is worth now, in GBP. */
  startValue: number
  /** Paid in each month, in today's money. */
  monthlyContribution: number
  years: number
  /** Annual inflation, %. */
  inflation: number
  /** Show values in today's money (inflation removed) rather than future pounds. */
  real: boolean
  reinvestDividends: boolean
  /** Trailing dividend yield, %: only used when dividends are not reinvested. */
  dividendYield: number
}

/** One year on the projection: year 0 is today. contributed is the start value plus everything paid in. */
export interface ScenarioPoint {
  year: number
  low: number
  expected: number
  high: number
  contributed: number
}

export interface MonteCarloPoint {
  year: number
  p10: number
  p50: number
  p90: number
  contributed: number
}

export interface ScenarioRates {
  low: number
  expected: number
  high: number
}

const monthly = (annualPct: number) => Math.pow(1 + annualPct / 100, 1 / 12) - 1

function growthRate(inputs: ProjectionInputs, annualPct: number) {
  return inputs.reinvestDividends ? annualPct : annualPct - inputs.dividendYield
}

/** Starting value plus contributions, per year, in the chosen units. */
function contributedPath(inputs: ProjectionInputs): number[] {
  const inflM = monthly(inputs.inflation)
  const out = [inputs.startValue]
  let paid = inputs.startValue
  let deflator = 1
  for (let m = 1; m <= inputs.years * 12; m++) {
    deflator *= 1 + inflM
    paid += inputs.monthlyContribution * deflator
    if (m % 12 === 0) out.push(inputs.real ? paid / deflator : paid)
  }
  return out
}

/** Value per year for one fixed annual return. */
export function projectAtRate(inputs: ProjectionInputs, annualPct: number): number[] {
  const r = monthly(growthRate(inputs, annualPct))
  const inflM = monthly(inputs.inflation)
  const out = [inputs.startValue]
  let value = inputs.startValue
  let deflator = 1
  for (let m = 1; m <= inputs.years * 12; m++) {
    deflator *= 1 + inflM
    value = value * (1 + r) + inputs.monthlyContribution * deflator
    if (m % 12 === 0) out.push(inputs.real ? value / deflator : value)
  }
  return out
}

export function projectScenarios(inputs: ProjectionInputs, rates: ScenarioRates): ScenarioPoint[] {
  const low = projectAtRate(inputs, rates.low)
  const expected = projectAtRate(inputs, rates.expected)
  const high = projectAtRate(inputs, rates.high)
  const contributed = contributedPath(inputs)
  return expected.map((_, year) => ({
    year,
    low: low[year],
    expected: expected[year],
    high: high[year],
    contributed: contributed[year],
  }))
}

export interface MonteCarloOptions {
  /** Expected (mean) annual return, %. */
  expected: number
  /** Annual volatility (standard deviation of returns), %. */
  volatility: number
  runs: number
  seed?: number
}

/** A small seeded generator (mulberry32), so a given seed always draws the same paths. */
export function seededRandom(seed: number): () => number {
  let a = seed >>> 0
  return () => {
    a = (a + 0x6d2b79f5) >>> 0
    let t = a
    t = Math.imul(t ^ (t >>> 15), t | 1)
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function normal(random: () => number): number {
  // Box–Muller; 1 - random() keeps the log argument above zero.
  const u = 1 - random()
  const v = random()
  return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * v)
}

function percentile(sorted: Float64Array, p: number): number {
  const at = (sorted.length - 1) * p
  const lo = Math.floor(at)
  const hi = Math.ceil(at)
  return sorted[lo] + (sorted[hi] - sorted[lo]) * (at - lo)
}

/**
 * Random monthly log-normal returns whose mean matches the expected annual return. Returns the 10th, 50th
 * and 90th percentile values for each year.
 */
export function projectMonteCarlo(inputs: ProjectionInputs, options: MonteCarloOptions): MonteCarloPoint[] {
  const random = seededRandom(options.seed ?? 42)
  const sigma = options.volatility / 100 / Math.sqrt(12)
  const mu = Math.log(1 + growthRate(inputs, options.expected) / 100) / 12 - (sigma * sigma) / 2
  const inflM = monthly(inputs.inflation)
  const years = inputs.years
  const runs = Math.max(1, Math.round(options.runs))
  // byYear[y][run]
  const byYear = Array.from({ length: years + 1 }, () => new Float64Array(runs))
  for (let run = 0; run < runs; run++) {
    let value = inputs.startValue
    let deflator = 1
    byYear[0][run] = value
    for (let m = 1; m <= years * 12; m++) {
      deflator *= 1 + inflM
      value = value * Math.exp(mu + sigma * normal(random)) + inputs.monthlyContribution * deflator
      if (m % 12 === 0) byYear[m / 12][run] = inputs.real ? value / deflator : value
    }
  }
  const contributed = contributedPath(inputs)
  return byYear.map((values, year) => {
    values.sort()
    return {
      year,
      p10: percentile(values, 0.1),
      p50: percentile(values, 0.5),
      p90: percentile(values, 0.9),
      contributed: contributed[year],
    }
  })
}

/** The ISA allowance per tax year. */
export const ISA_ALLOWANCE = 20_000
