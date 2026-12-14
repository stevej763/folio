import type { Market, WatchlistStatus } from '../api/types'
import { useDisclosure } from '../hooks/useDisclosure'
import { PHONE, useMediaQuery } from '../hooks/useMediaQuery'
import { type AssetGroup, isFiltering, type TableFilter } from '../lib/holdings'
import { FilterIcon } from './icons'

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

/**
 * Search, type, market (and status) filters above a holdings or watchlist table. Phones get one row:
 * the types as chips, then a Filter button opening the rest.
 */
export function TableFilters(props: Props) {
  const phone = useMediaQuery(PHONE)
  return phone ? <PhoneTableFilters {...props} /> : <WideTableFilters {...props} />
}

function WideTableFilters({ filter, onChange, onClear, noun, showStatus = false }: Props) {
  return (
    <div className="feed-filters table-filters">
      <div className="segmented" role="radiogroup" aria-label={`Filter ${noun} by type`}>
        <TypeOptions filter={filter} onChange={onChange} noun={noun} />
      </div>
      <div className="filter-selects">
        <Selects filter={filter} onChange={onChange} noun={noun} showStatus={showStatus} />
      </div>
      <SearchBox filter={filter} onChange={onChange} noun={noun} />
      {isFiltering(filter) && (
        <button type="button" onClick={onClear}>
          Clear
        </button>
      )}
    </div>
  )
}

function PhoneTableFilters({ filter, onChange, onClear, noun, showStatus = false }: Props) {
  const panel = useDisclosure()
  // Type is always on show as chips; the count is what's hidden behind the button.
  const hidden = [filter.market, showStatus ? filter.status : null, filter.q.trim() || null].filter(Boolean).length
  return (
    <div className="table-filters phone-filters">
      <div className="phone-filter-row">
        <div className="type-chips" role="radiogroup" aria-label={`Filter ${noun} by type`}>
          <TypeOptions filter={filter} onChange={onChange} noun={noun} />
        </div>
        <button
          type="button"
          className="icon-filter-button"
          aria-label={`Filter and search ${noun}${hidden ? ` (${hidden} on)` : ''}`}
          data-active={hidden > 0}
          {...panel.buttonProps}
        >
          <FilterIcon />
          {hidden > 0 && (
            <span className="filter-badge" aria-hidden="true">
              {hidden}
            </span>
          )}
        </button>
      </div>
      {panel.open && (
        <div className="phone-filter-panel" {...panel.panelProps}>
          <Selects filter={filter} onChange={onChange} noun={noun} showStatus={showStatus} />
          <SearchBox filter={filter} onChange={onChange} noun={noun} />
          {isFiltering(filter) && (
            <button type="button" onClick={onClear}>
              Clear
            </button>
          )}
        </div>
      )}
    </div>
  )
}

type Part = Pick<Props, 'filter' | 'onChange' | 'noun'>

function TypeOptions({ filter, onChange, noun }: Part) {
  return TYPES.map((t) => (
    <label key={t.label}>
      <input
        type="radio"
        name={`${noun}-type`}
        checked={filter.type === t.value}
        onChange={() => onChange({ type: t.value })}
      />{' '}
      {t.label}
    </label>
  ))
}

function Selects({ filter, onChange, noun, showStatus }: Part & { showStatus: boolean }) {
  return (
    <>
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
    </>
  )
}

function SearchBox({ filter, onChange, noun }: Part) {
  return (
    <input
      type="search"
      className="filter-search"
      placeholder={`Search ${noun}…`}
      aria-label={`Search ${noun}`}
      value={filter.q}
      onChange={(e) => onChange({ q: e.target.value })}
    />
  )
}
