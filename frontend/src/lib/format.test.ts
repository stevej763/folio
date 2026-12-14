import { describe, expect, it } from 'vitest'
import { changeClass, formatLondonTime, formatMoney, formatPercent, formatPrice, isLseOpen, timeAgo } from './format'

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
