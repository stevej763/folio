const LONDON = 'Europe/London'

/**
 * Formats a price as the market quotes it. London shares are quoted in pence (GBX), which UK investors
 * read as "115.50p"; everything else uses its currency symbol.
 */
export function formatPrice(amount: number | null | undefined, currency: string | null | undefined): string {
  if (amount === null || amount === undefined) return '–'
  if (currency === 'GBX' || currency === 'GBp') {
    return `${amount.toLocaleString('en-GB', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}p`
  }
  return formatMoney(amount, currency)
}

/** Money in a major currency: £1,155.00, $3,386.50. */
export function formatMoney(amount: number | null | undefined, currency: string | null | undefined): string {
  if (amount === null || amount === undefined) return '–'
  if (!currency) return amount.toLocaleString('en-GB', { maximumFractionDigits: 2 })
  try {
    return new Intl.NumberFormat('en-GB', { style: 'currency', currency }).format(amount)
  } catch {
    return `${amount.toLocaleString('en-GB', { maximumFractionDigits: 2 })} ${currency}`
  }
}

export function formatPercent(value: number | null | undefined, signed = true, decimals = 2): string {
  if (value === null || value === undefined) return '–'
  const sign = signed && value > 0 ? '+' : ''
  return `${sign}${value.toFixed(decimals)}%`
}

/** Index levels and FX rates: no currency symbol. */
export function formatLevel(value: number | null | undefined, decimals = 2): string {
  if (value === null || value === undefined) return '–'
  return value.toLocaleString('en-GB', { minimumFractionDigits: decimals, maximumFractionDigits: decimals })
}

/** "11 Dec, 07:00" in London time, whatever the browser's time zone. */
export function formatLondonTime(iso: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(iso))
}

/** The London calendar day a moment falls on, as "2026-12-14": for grouping by day. */
export function londonDayKey(iso: string | Date): string {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date(iso))
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? ''
  return `${get('year')}-${get('month')}-${get('day')}`
}

/** "07:05" in London time. */
export function formatLondonClock(iso: string): string {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(new Date(iso))
}

/** A heading for a London day: "Today · Mon 14 Dec", "Yesterday · Sun 13 Dec", or "Fri 12 Dec". */
export function formatLondonDay(iso: string, now: Date = new Date()): string {
  const day = new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  }).format(new Date(iso))
  const key = londonDayKey(iso)
  const today = londonDayKey(now)
  if (key === today) return `Today · ${day}`
  // The day before today's date, by calendar (noon UTC avoids any clock-change edge).
  const yesterday = new Date(`${today}T12:00:00Z`)
  yesterday.setUTCDate(yesterday.getUTCDate() - 1)
  if (key === yesterday.toISOString().slice(0, 10)) return `Yesterday · ${day}`
  return day
}

/** "2 Nov 2026", in London time. */
export function formatDate(iso: string): string {
  return new Intl.DateTimeFormat('en-GB', { timeZone: LONDON, day: 'numeric', month: 'short', year: 'numeric' }).format(
    new Date(iso),
  )
}

/** "just now", "5m", "3h", "2d". */
export function timeAgo(iso: string, now: Date = new Date()): string {
  const seconds = Math.max(0, Math.round((now.getTime() - new Date(iso).getTime()) / 1000))
  if (seconds < 60) return 'just now'
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes}m`
  const hours = Math.floor(minutes / 60)
  if (hours < 48) return `${hours}h`
  return `${Math.floor(hours / 24)}d`
}

/** "just now", "5m ago", "3h ago", "2d ago". */
export function ago(iso: string, now: Date = new Date()): string {
  const t = timeAgo(iso, now)
  return t === 'just now' ? t : `${t} ago`
}

/** A count with thousands shortened: 950, "18k", "1.5k", "2m". */
export function formatCompact(n: number): string {
  return new Intl.NumberFormat('en-GB', { notation: 'compact', maximumFractionDigits: 1 }).format(n).toLowerCase()
}

/**
 * Whether the London Stock Exchange's continuous trading session is open: weekdays 08:00-16:30 London
 * time. Bank holidays are not accounted for.
 */
export function isLseOpen(now: Date = new Date()): boolean {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: LONDON,
    weekday: 'short',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(now)
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? ''
  if (get('weekday') === 'Sat' || get('weekday') === 'Sun') return false
  const minutes = Number(get('hour')) * 60 + Number(get('minute'))
  return minutes >= 8 * 60 && minutes < 16 * 60 + 30
}

export function currencyLabel(code: string): string {
  return code === 'GBX' ? 'pence (p)' : code === 'GBP' ? 'pounds (£)' : code
}

/** CSS class for a change: "up", "down" or "flat". */
export function changeClass(value: number | null | undefined): string {
  if (value === null || value === undefined || value === 0) return 'flat'
  return value > 0 ? 'up' : 'down'
}
