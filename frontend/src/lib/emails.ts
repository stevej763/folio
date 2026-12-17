import type { BankHolidayStatus, EmailKind, EmailSettings, RoundupKind } from '../api/types'
import { formatLondonClock, londonDayKey } from './format'

/** The round-ups, in the order they're listed, with when each goes out and what it compares. */
export const ROUNDUPS: { kind: RoundupKind; label: string; when: string }[] = [
  { kind: 'WEEKLY', label: 'Weekly round-up', when: 'Saturday mornings: the week against the week before' },
  { kind: 'MONTHLY', label: 'Monthly round-up', when: 'On the 1st: the month against the month before' },
  { kind: 'YEARLY', label: 'End of year review', when: 'On 1 January: the year against the year before' },
]

export const EMAIL_NAMES: Record<EmailKind, string> = {
  DAILY: 'Daily update',
  WEEKLY: 'Weekly round-up',
  MONTHLY: 'Monthly round-up',
  YEARLY: 'End of year review',
}

const DAY_LABEL = new Intl.DateTimeFormat('en-GB', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  timeZone: 'UTC',
})

/** A London date as "Fri 18 Dec". */
export function formatDay(iso: string): string {
  return DAY_LABEL.format(new Date(`${iso}T00:00:00Z`))
}

/** Whether an email goes out on a London date, ignoring the time. */
function goesOutOn(kind: EmailKind, day: string, skip: string | undefined): boolean {
  const date = new Date(`${day}T00:00:00Z`)
  switch (kind) {
    case 'DAILY':
      return date.getUTCDay() >= 1 && date.getUTCDay() <= 5 && day !== skip
    case 'WEEKLY':
      return date.getUTCDay() === 6
    case 'MONTHLY':
      return date.getUTCDate() === 1
    case 'YEARLY':
      return date.getUTCMonth() === 0 && date.getUTCDate() === 1
  }
}

/**
 * When an email next goes out: the daily one on the next weekday that isn't the next bank holiday, the weekly
 * on the next Saturday, the monthly on the 1st and the end-of-year review on 1 January, all at the send time.
 * `day` is the London date; `label` reads "Fri 18 Dec, 07:00" for the daily email and "Sat 19 Dec" for the rest.
 * Null when the email is off or mail isn't set up.
 */
export function nextSend(
  kind: EmailKind,
  settings: EmailSettings,
  holidays: BankHolidayStatus | undefined,
  now: Date = new Date(),
): { day: string; label: string } | null {
  const record = kind === 'DAILY' ? settings : settings.roundups?.find((r) => r.kind === kind)
  if (!settings.mailConfigured || !record?.enabled) return null
  const today = londonDayKey(now)
  const passedToday = formatLondonClock(now.toISOString()) >= settings.sendTime
  const skip = holidays?.next?.day
  const cursor = new Date(`${today}T00:00:00Z`)
  for (let i = 0; i < 400; i++, cursor.setUTCDate(cursor.getUTCDate() + 1)) {
    const day = cursor.toISOString().slice(0, 10)
    if (i === 0 && passedToday) continue
    if (!goesOutOn(kind, day, skip)) continue
    return { day, label: kind === 'DAILY' ? `${formatDay(day)}, ${settings.sendTime}` : formatDay(day) }
  }
  return null
}
