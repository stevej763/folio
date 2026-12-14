import type { HistoryPoint } from '../api/types'

export type HistoryRange = '1M' | '3M' | '6M' | '1Y' | 'ALL'

export const RANGES: { value: HistoryRange; label: string; months: number | null }[] = [
  { value: '1M', label: '1M', months: 1 },
  { value: '3M', label: '3M', months: 3 },
  { value: '6M', label: '6M', months: 6 },
  { value: '1Y', label: '1Y', months: 12 },
  { value: 'ALL', label: 'All', months: null },
]

/** yyyy-mm-dd of the first day in the range, counted back from `today` (yyyy-mm-dd); null for all. */
export function rangeStart(range: HistoryRange, today: string): string | null {
  const months = RANGES.find((r) => r.value === range)?.months ?? null
  if (months === null) return null
  const [y, m, d] = today.split('-').map(Number)
  const start = new Date(Date.UTC(y, m - 1 - months, d))
  return start.toISOString().slice(0, 10)
}

export function inRange(points: HistoryPoint[], range: HistoryRange, today: string): HistoryPoint[] {
  const start = rangeStart(range, today)
  return start === null ? points : points.filter((p) => p.date >= start)
}

export interface RangeStats {
  latest: HistoryPoint
  /** Change in value from the first to the last point. */
  change: number
  changePercent: number | null
  /** The change less what was paid in over the same days: the gain from the market. Null without deposits data. */
  growth: number | null
  high: HistoryPoint
  low: HistoryPoint
}

/** Figures for the points shown; null with fewer than one valued point. */
export function rangeStats(points: HistoryPoint[]): RangeStats | null {
  const valued = points.filter((p): p is HistoryPoint & { value: number } => p.value !== null)
  if (valued.length === 0) return null
  const first = valued[0]
  const latest = valued[valued.length - 1]
  const change = latest.value - first.value
  const paidIn =
    first.netContributed !== null && latest.netContributed !== null
      ? latest.netContributed - first.netContributed
      : null
  return {
    latest,
    change,
    changePercent: first.value !== 0 ? (change / first.value) * 100 : null,
    growth: paidIn === null ? null : change - paidIn,
    high: valued.reduce((a, b) => (b.value > a.value ? b : a)),
    low: valued.reduce((a, b) => (b.value < a.value ? b : a)),
  }
}

/** Today's date in London, yyyy-mm-dd. */
export function londonToday(now: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/London' }).format(now)
}

/** "14 Dec" or, across years, "Dec 26". */
export function formatDay(date: string, withYear = false): string {
  const [y, m, d] = date.split('-').map(Number)
  const at = new Date(Date.UTC(y, m - 1, d))
  return new Intl.DateTimeFormat(
    'en-GB',
    withYear
      ? { timeZone: 'UTC', month: 'short', year: '2-digit' }
      : { timeZone: 'UTC', day: 'numeric', month: 'short' },
  ).format(at)
}

/** £12.3k, £1.2m: for chart axes. */
export function formatCompactGbp(value: number): string {
  return new Intl.NumberFormat('en-GB', {
    style: 'currency',
    currency: 'GBP',
    notation: 'compact',
    maximumFractionDigits: 1,
  }).format(value)
}
