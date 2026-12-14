/** London-time helpers for building fixtures relative to "now", so the mock data always looks fresh. */

const LONDON = 'Europe/London'

/**
 * The mock data's "now": the real time, or the instant in MOCK_NOW (e.g. 2026-12-14T10:30:00Z) if set.
 * The screenshot script sets it, so the images don't change with the date and time they're taken at.
 */
export function mockNow(): Date {
  const fixed = process.env.MOCK_NOW
  return fixed ? new Date(fixed) : new Date()
}

/** Minutes London is ahead of UTC at a given instant (0 in winter, 60 in summer). */
function londonOffsetMinutes(at: Date): number {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).formatToParts(at)
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value)
  const asUtc = Date.UTC(get('year'), get('month') - 1, get('day'), get('hour'), get('minute'))
  return Math.round((asUtc - Math.floor(at.getTime() / 60_000) * 60_000) / 60_000)
}

function londonDate(at: Date): { y: number; m: number; d: number; weekday: number } {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(at)
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value)
  const y = get('year')
  const m = get('month')
  const d = get('day')
  return { y, m, d, weekday: new Date(Date.UTC(y, m - 1, d)).getUTCDay() }
}

/** The instant at hh:mm London time on the London date `daysAgo` days before `now`. */
export function londonAt(now: Date, daysAgo: number, hh: number, mm = 0): Date {
  const { y, m, d } = londonDate(now)
  const guess = new Date(Date.UTC(y, m - 1, d - daysAgo, hh, mm))
  return new Date(guess.getTime() - londonOffsetMinutes(guess) * 60_000)
}

export function minutesAgo(now: Date, minutes: number): Date {
  return new Date(now.getTime() - minutes * 60_000)
}

/**
 * How many days back the latest weekday 07:00 RNS release was: today if it is a weekday past 07:00
 * London time, otherwise the previous weekday.
 */
export function daysSinceRnsMorning(now: Date): number {
  for (let back = 0; back < 7; back++) {
    const at = londonAt(now, back, 7)
    const { weekday } = londonDate(at)
    if (weekday !== 0 && weekday !== 6 && at.getTime() <= now.getTime()) return back
  }
  return 1
}

export function iso(date: Date): string {
  return date.toISOString()
}
