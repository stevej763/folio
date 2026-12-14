import type { Market, WatchlistStatus } from '../api/types'
import { type AssetGroup, isFiltering, type TableFilter } from '../lib/holdings'

interface Props {
  filter: TableFilter
  onChange: (patch: Partial<TableFilter>) => void
  onClear: () => void
  /** What the search box looks through, e.g. "holdings". */
  noun: string
  /** Owned / watching, for the watchlist. */
  showStatus?: boolean
}

const TYPES: { value: AssetGroup | null; label: string }[] = [
  { value: null, label: 'All' },
  { value: 'STOCK', label: 'Stocks' },
  { value: 'FUND', label: 'ETFs & funds' },
]

/** Search, type, market (and status) filters above a holdings or watchlist table. */
export function TableFilters({ filter, onChange, onClear, noun, showStatus = false }: Props) {
  return (
    <div className="feed-filters table-filters">
      <div className="segmented" role="radiogroup" aria-label={`Filter ${noun} by type`}>
        {TYPES.map((t) => (
          <label key={t.label}>
            <input
              type="radio"
              name={`${noun}-type`}
              checked={filter.type === t.value}
              onChange={() => onChange({ type: t.value })}
            />{' '}
            {t.label}
          </label>
        ))}
      </div>
      <div className="filter-selects">
        <select
          aria-label={`Filter ${noun} by market`}
          value={filter.market ?? ''}
          onChange={(e) => onChange({ market: (e.target.value || null) as Market | null })}
        >
          <option value="">London and US</option>
          <option value="UK">London only</option>
          <option value="US">US only</option>
        </select>
        {showStatus && (
          <select
            aria-label={`Filter ${noun} by status`}
            value={filter.status ?? ''}
            onChange={(e) => onChange({ status: (e.target.value || null) as WatchlistStatus | null })}
          >
            <option value="">Owned and watching</option>
            <option value="OWNED">Owned</option>
            <option value="WATCHING">Watching</option>
          </select>
        )}
      </div>
      <input
        type="search"
        className="filter-search"
        placeholder={`Search ${noun}…`}
        aria-label={`Search ${noun}`}
        value={filter.q}
        onChange={(e) => onChange({ q: e.target.value })}
      />
      {isFiltering(filter) && (
        <button type="button" onClick={onClear}>
          Clear
        </button>
      )}
    </div>
  )
}
