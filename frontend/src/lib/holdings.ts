import type { AssetType, Holding, Market, WatchlistItem, WatchlistStatus } from '../api/types'

/** The dashboard's two groups: single shares, and ETFs with other funds. */
export type AssetGroup = 'STOCK' | 'FUND'

export const ASSET_GROUPS: { group: AssetGroup; label: string }[] = [
  { group: 'STOCK', label: 'Stocks' },
  { group: 'FUND', label: 'ETFs & funds' },
]

/** Unclassified listings count as stocks. */
export function assetGroup(type: AssetType | null): AssetGroup {
  return type === 'ETF' || type === 'FUND' ? 'FUND' : 'STOCK'
}

export interface TableFilter {
  q: string
  type: AssetGroup | null
  market: Market | null
  status: WatchlistStatus | null
}

export const NO_FILTER: TableFilter = { q: '', type: null, market: null, status: null }

export function isFiltering(f: TableFilter): boolean {
  return f.q.trim() !== '' || f.type !== null || f.market !== null || f.status !== null
}

function matches(f: TableFilter, row: { symbol: string; name: string; market: Market; assetType: AssetType | null }) {
  const q = f.q.trim().toLowerCase()
  if (q && !row.symbol.toLowerCase().includes(q) && !row.name.toLowerCase().includes(q)) return false
  if (f.type && assetGroup(row.assetType) !== f.type) return false
  if (f.market && row.market !== f.market) return false
  return true
}

export function filterHoldings(holdings: Holding[], f: TableFilter): Holding[] {
  return holdings.filter((h) => matches(f, h))
}

export function filterWatchlist(items: WatchlistItem[], f: TableFilter): WatchlistItem[] {
  return items.filter((item) => (!f.status || item.status === f.status) && matches(f, item.company))
}

export interface Subtotal {
  valueGbp: number
  costGbp: number
  gainGbp: number
  /** Null unless every holding has a value and a cost, as with the server's totals. */
  gainPercent: number | null
  complete: boolean
}

const round2 = (n: number) => Math.round(n * 100) / 100

/** Totals for some holdings, worked out the same way as the server's portfolio totals. */
export function subtotal(holdings: Holding[]): Subtotal {
  let value = 0
  let cost = 0
  let complete = true
  for (const h of holdings) {
    if (h.valueGbp === null || h.costGbp === null) complete = false
    if (h.valueGbp !== null) value += h.valueGbp
    if (h.costGbp !== null) cost += h.costGbp
  }
  const gain = value - cost
  return {
    valueGbp: round2(value),
    costGbp: round2(cost),
    gainGbp: round2(gain),
    gainPercent: complete && cost !== 0 ? round2((gain * 100) / cost) : null,
    complete,
  }
}

/**
 * A value's share of the whole portfolio, as a percentage; null when either is missing. Always against
 * the whole portfolio, so a holding's weight doesn't change when the table is filtered.
 */
export function weight(valueGbp: number | null, portfolioGbp: number | null): number | null {
  if (valueGbp === null || portfolioGbp === null || portfolioGbp === 0) return null
  return (valueGbp * 100) / portfolioGbp
}

/** Holdings split into groups, in display order, leaving out empty groups. */
export function groupHoldings(holdings: Holding[]) {
  return ASSET_GROUPS.map(({ group, label }) => {
    const rows = holdings.filter((h) => assetGroup(h.assetType) === group)
    return { group, label, rows, subtotal: subtotal(rows) }
  }).filter((g) => g.rows.length > 0)
}

const wholePounds = new Intl.NumberFormat('en-GB', { style: 'currency', currency: 'GBP', maximumFractionDigits: 0 })

/**
 * A gain in pounds and percent on one short line, for the phone holdings list: "+£132.72 · +4.4%".
 * When that would be too wide for its column (over 16 characters), whole pounds and whole percent:
 * "+£4,534 · +181%". Signed, so a loss doesn't rely on colour.
 */
export function compactGain(gainGbp: number | null, gainPercent: number | null): string {
  if (gainGbp === null) return '–'
  const sign = (v: number) => (v > 0 ? '+' : v < 0 ? '−' : '')
  const pct = (decimals: number) =>
    gainPercent === null ? '' : ` · ${sign(gainPercent)}${Math.abs(gainPercent).toFixed(decimals)}%`
  const money = new Intl.NumberFormat('en-GB', { style: 'currency', currency: 'GBP' }).format(Math.abs(gainGbp))
  const full = `${sign(gainGbp)}${money}${pct(1)}`
  if (full.length <= 16) return full
  return `${sign(gainGbp)}${wholePounds.format(Math.abs(gainGbp))}${pct(0)}`
}
