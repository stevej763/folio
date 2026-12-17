import { describe, expect, it } from 'vitest'
import type { BankHolidayStatus, EmailSettings } from '../api/types'
import { formatDay, nextSend } from './emails'

const roundup = (kind: 'WEEKLY' | 'MONTHLY' | 'YEARLY', enabled = true) => ({
  kind,
  enabled,
  lastSentOn: null,
  lastAttemptAt: null,
  lastError: null,
})

const settings: EmailSettings = {
  enabled: true,
  recipient: 'me@example.com',
  sendTime: '07:00',
  mailConfigured: true,
  from: 'folio@example.com',
  lastSentOn: null,
  lastAttemptAt: null,
  lastError: null,
  roundups: [roundup('WEEKLY'), roundup('MONTHLY'), roundup('YEARLY')],
  whatHappened: false,
  aiAvailable: true,
}

const holiday = (day: string): BankHolidayStatus => ({
  known: 1,
  next: { day, title: 'Christmas Day' },
  knownUntil: day,
  lastSync: null,
})

// 17 December 2026 is a Thursday.
const thursdayMorning = new Date('2026-12-17T06:00:00Z')
const thursdayNoon = new Date('2026-12-17T12:00:00Z')

describe('nextSend', () => {
  it('sends the daily email later today if the send time is still ahead, else the next weekday', () => {
    expect(nextSend('DAILY', settings, undefined, thursdayMorning)).toEqual({
      day: '2026-12-17',
      label: 'Thu 17 Dec, 07:00',
    })
    expect(nextSend('DAILY', settings, undefined, thursdayNoon)).toEqual({
      day: '2026-12-18',
      label: 'Fri 18 Dec, 07:00',
    })
  })

  it('skips weekends and the next bank holiday', () => {
    const fridayNoon = new Date('2026-12-18T12:00:00Z')
    expect(nextSend('DAILY', settings, undefined, fridayNoon)?.label).toBe('Mon 21 Dec, 07:00')
    expect(nextSend('DAILY', settings, holiday('2026-12-21'), fridayNoon)?.label).toBe('Tue 22 Dec, 07:00')
  })

  it('sends the round-ups on Saturday, the 1st and 1 January, with no time', () => {
    expect(nextSend('WEEKLY', settings, undefined, thursdayNoon)?.label).toBe('Sat 19 Dec')
    expect(nextSend('MONTHLY', settings, undefined, thursdayNoon)?.label).toBe('Fri 1 Jan')
    expect(nextSend('YEARLY', settings, undefined, thursdayNoon)?.label).toBe('Fri 1 Jan')
    expect(nextSend('MONTHLY', settings, undefined, new Date('2027-01-31T12:00:00Z'))?.label).toBe('Mon 1 Feb')
  })

  it('is null when the email is off or mail is not set up', () => {
    expect(nextSend('DAILY', { ...settings, enabled: false }, undefined, thursdayNoon)).toBeNull()
    expect(
      nextSend('WEEKLY', { ...settings, roundups: [roundup('WEEKLY', false)] }, undefined, thursdayNoon),
    ).toBeNull()
    expect(nextSend('DAILY', { ...settings, mailConfigured: false }, undefined, thursdayNoon)).toBeNull()
  })
})

describe('formatDay', () => {
  it('reads like "Fri 18 Dec"', () => {
    expect(formatDay('2026-12-18')).toBe('Fri 18 Dec')
  })
})
