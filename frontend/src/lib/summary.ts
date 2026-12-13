import type { Portfolio } from '../api/types'

export interface PortfolioSummary {
  valueGbp: number
  gainGbp: number
  gainPercent: number | null
  /** Today's move in pounds, from each holding's value and day change %. Null when nothing is priced. */
  dayChangeGbp: number | null
  dayChangePercent: number | null
  /** False when a price, cost or day change is missing, so a figure covers only some holdings. */
  complete: boolean
}

/** Headline figures for the dashboard: total value, today's move and total gain, all in pounds. */
export function summarise(portfolio: Portfolio): PortfolioSummary {
  let dayChange = 0
  let previousValue = 0
  let priced = 0
  for (const h of portfolio.holdings) {
    if (h.valueGbp === null || h.dayChangePercent === null) continue
    const change = (h.valueGbp * h.dayChangePercent) / (100 + h.dayChangePercent)
    dayChange += change
    previousValue += h.valueGbp - change
    priced++
  }
  const { totals } = portfolio
  return {
    valueGbp: totals.valueGbp,
    gainGbp: totals.gainGbp,
    gainPercent: totals.gainPercent,
    dayChangeGbp: priced ? Math.round(dayChange * 100) / 100 : null,
    dayChangePercent: priced && previousValue ? (dayChange / previousValue) * 100 : null,
    complete: totals.complete && priced === portfolio.holdings.length,
  }
}

/** A pound amount with an explicit sign, so gains and losses don't rely on colour: +£12.40, −£3.10. */
export function signed(formatted: string, value: number | null | undefined): string {
  if (value === null || value === undefined || formatted === '–') return formatted
  if (value > 0) return `+${formatted}`
  if (value < 0) return `−${formatted.replace(/^-/, '')}`
  return formatted
}
