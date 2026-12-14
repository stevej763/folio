import type { EmailKind, RoundupKind } from '../api/types'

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
