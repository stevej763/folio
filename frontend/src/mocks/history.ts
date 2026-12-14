/** Mock portfolio history: about four months of nightly values and a year and a bit of deposits. */
import type { CashMovement, Contributions, HistoryPoint, SnapshotStatus } from '../api/types.ts'
import { seededRandom } from '../lib/projection.ts'

const DAY = 86_400_000
const HISTORY_DAYS = 120
/** Matches the mock Trading 212 total value, so the last point agrees with the dashboard. */
const LATEST_VALUE = 31_842.17

const ymd = (at: Date) => at.toISOString().slice(0, 10)

/** An opening deposit, then £500 at the start of each month, and one withdrawal. */
export function buildMovements(now: Date): CashMovement[] {
  const raw: { date: string; type: string; amount: number }[] = []
  const start = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - 14, 3))
  raw.push({ date: ymd(start), type: 'DEPOSIT', amount: 20_000 })
  for (let m = 13; m >= 0; m--) {
    const d = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - m, 1))
    if (d.getTime() < now.getTime() - DAY) raw.push({ date: ymd(d), type: 'DEPOSIT', amount: 500 })
  }
  raw.push({ date: ymd(new Date(now.getTime() - 50 * DAY)), type: 'WITHDRAW', amount: -300 })
  raw.sort((a, b) => a.date.localeCompare(b.date))
  let running = 0
  return raw.map((r) => {
    running += r.amount
    return { ...r, netContributed: running }
  })
}

export function buildContributions(now: Date): Contributions {
  const movements = buildMovements(now)
  const yearAgo = ymd(new Date(now.getTime() - 365 * DAY))
  const lastYear = movements.filter((m) => m.date > yearAgo).reduce((sum, m) => sum + m.amount, 0)
  return {
    netContributed: movements[movements.length - 1]?.netContributed ?? 0,
    averageMonthly: Math.round((lastYear / 12) * 100) / 100,
    firstDeposit: movements[0]?.date ?? null,
    movements: [...movements].reverse(),
  }
}

/** A gently rising, noisy walk that ends at the current value; one point per day up to yesterday. */
export function buildHistory(now: Date): HistoryPoint[] {
  const movements = buildMovements(now)
  const random = seededRandom(2026)
  const steps = Array.from({ length: HISTORY_DAYS }, () => 0.0004 + (random() - 0.5) * 0.018)
  // Walk backwards from the latest value so the series ends where the dashboard is.
  const values: number[] = new Array(HISTORY_DAYS)
  values[HISTORY_DAYS - 1] = LATEST_VALUE
  for (let i = HISTORY_DAYS - 2; i >= 0; i--) {
    const date = ymd(new Date(now.getTime() - (HISTORY_DAYS - i - 1) * DAY))
    const deposit = movements.filter((m) => m.date === date).reduce((s, m) => s + m.amount, 0)
    values[i] = (values[i + 1] - deposit) / (1 + steps[i + 1])
  }
  return values.map((value, i) => {
    const date = ymd(new Date(now.getTime() - (HISTORY_DAYS - i) * DAY))
    const paid = movements.filter((m) => m.date <= date).at(-1)?.netContributed ?? 0
    const cash = 1_000 + Math.round(random() * 400)
    return {
      date,
      value: Math.round(value * 100) / 100,
      cash,
      investedValue: Math.round((value - cash) * 100) / 100,
      investedCost: Math.round((paid - cash) * 100) / 100,
      netContributed: paid,
    }
  })
}

export function buildSnapshotStatus(now: Date, empty: boolean): SnapshotStatus {
  const history = empty ? [] : buildHistory(now)
  return {
    latest: history.at(-1)?.date ?? null,
    days: history.length,
    lastRun: null,
  }
}
