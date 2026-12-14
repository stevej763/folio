import { describe, expect, it } from 'vitest'
import {
  changeClass,
  formatLondonClock,
  formatLondonDay,
  formatLondonTime,
  formatMoney,
  formatPercent,
  formatPrice,
  isLseOpen,
  londonDayKey,
  timeAgo,
} from './format'

describe('formatPrice', () => {
  it('shows London prices in pence', () => {
    expect(formatPrice(115.5, 'GBX')).toBe('115.50p')
    expect(formatPrice(1234.5, 'GBp')).toBe('1,234.50p')
  })

  it('uses currency symbols otherwise', () => {
    expect(formatPrice(338.65, 'USD')).toBe('US$338.65')
    expect(formatMoney(1155, 'GBP')).toBe('£1,155.00')
    expect(formatPrice(null, 'GBX')).toBe('–')
  })
})

describe('formatPercent and changeClass', () => {
  it('signs gains', () => {
    expect(formatPercent(3.678)).toBe('+3.68%')
    expect(formatPercent(-0.81)).toBe('-0.81%')
    expect(formatPercent(46.917, false, 1)).toBe('46.9%')
    expect(changeClass(-1)).toBe('down')
    expect(changeClass(0)).toBe('flat')
  })
})

describe('London time', () => {
  it('formats in London time in winter and summer', () => {
    expect(formatLondonTime('2026-12-11T07:00:00Z')).toBe('11 Dec, 07:00')
    expect(formatLondonTime('2026-07-01T06:00:00Z')).toBe('1 Jul, 07:00')
  })

  it('knows when the LSE is trading', () => {
    expect(isLseOpen(new Date('2026-12-14T07:59:00Z'))).toBe(false) // Monday, GMT
    expect(isLseOpen(new Date('2026-12-14T08:00:00Z'))).toBe(true)
    expect(isLseOpen(new Date('2026-12-14T16:30:00Z'))).toBe(false)
    expect(isLseOpen(new Date('2026-07-01T07:30:00Z'))).toBe(true) // 08:30 BST
    expect(isLseOpen(new Date('2026-12-12T11:00:00Z'))).toBe(false) // Saturday
  })

  it('describes ages briefly', () => {
    const now = new Date('2026-12-13T12:00:00Z')
    expect(timeAgo('2026-12-13T11:59:30Z', now)).toBe('just now')
    expect(timeAgo('2026-12-13T11:55:00Z', now)).toBe('5m')
    expect(timeAgo('2026-12-13T09:00:00Z', now)).toBe('3h')
    expect(timeAgo('2026-12-10T12:00:00Z', now)).toBe('3d')
  })
})

describe('London days and clock times', () => {
  it('puts a moment on its London calendar day, across the clock changes', () => {
    // GMT: midnight UTC is midnight in London.
    expect(londonDayKey('2026-12-14T00:05:00Z')).toBe('2026-12-14')
    expect(londonDayKey('2026-12-13T23:55:00Z')).toBe('2026-12-13')
    // BST: 23:30 UTC is already the next day in London.
    expect(londonDayKey('2026-07-01T23:30:00Z')).toBe('2026-07-02')
    // The night the clocks go back (25 Oct 2026, 02:00 BST -> 01:00 GMT).
    expect(londonDayKey('2026-10-24T23:30:00Z')).toBe('2026-10-25')
    expect(londonDayKey('2026-10-25T23:30:00Z')).toBe('2026-10-25')
    // The night the clocks go forward (29 Mar 2026, 01:00 GMT -> 02:00 BST).
    expect(londonDayKey('2026-03-28T23:59:00Z')).toBe('2026-03-28')
    expect(londonDayKey('2026-03-29T23:30:00Z')).toBe('2026-03-30')
  })

  it('shows the London clock time, 24-hour', () => {
    expect(formatLondonClock('2026-12-14T07:05:00Z')).toBe('07:05')
    expect(formatLondonClock('2026-07-01T06:00:00Z')).toBe('07:00')
    expect(formatLondonClock('2026-10-24T23:30:00Z')).toBe('00:30')
    expect(formatLondonClock('2026-03-29T00:30:00Z')).toBe('00:30')
    expect(formatLondonClock('2026-03-29T01:30:00Z')).toBe('02:30')
  })

  it('labels today and yesterday, and just the date before that', () => {
    const now = new Date('2026-12-14T10:00:00Z')
    expect(formatLondonDay('2026-12-14T07:00:00Z', now)).toBe('Today · Mon 14 Dec')
    expect(formatLondonDay('2026-12-13T23:59:00Z', now)).toBe('Yesterday · Sun 13 Dec')
    expect(formatLondonDay('2026-12-12T09:00:00Z', now)).toBe('Sat 12 Dec')
    // Just after midnight in BST, "today" is already the London date, not the UTC one.
    const summer = new Date('2026-07-01T23:30:00Z')
    expect(formatLondonDay('2026-07-01T23:15:00Z', summer)).toBe('Today · Thu 2 Jul')
    expect(formatLondonDay('2026-07-01T22:30:00Z', summer)).toBe('Yesterday · Wed 1 Jul')
  })
})
