import { useState } from 'react'
import { Link } from 'react-router'
import { useRemoveFromWatchlist, useUpdateWatchlistItem, useWatchlist } from '../api/hooks'
import type { WatchlistItem, WatchlistStatus } from '../api/types'
import { useTableFilter } from '../hooks/useTableFilter'
import { currencyLabel, formatLondonTime, formatPrice } from '../lib/format'
import { filterWatchlist, isFiltering } from '../lib/holdings'
import { TableFilters } from './TableFilters'

export function WatchlistTable() {
  const { data, isPending, isError } = useWatchlist()
  const [filter, setFilter, clearFilter] = useTableFilter()
  if (isPending) return <p className="state state-loading">Loading…</p>
  if (isError) return <p className="state state-error">Could not load the watchlist.</p>
  if (data.length === 0)
    return <p className="state state-empty">Your watchlist is empty. Search above to add a company.</p>
  // Owned first, then watching, each alphabetical: the two groups are easy to tell apart.
  const sorted = filterWatchlist(data, filter).sort(
    (a, b) => a.status.localeCompare(b.status) || a.company.symbol.localeCompare(b.company.symbol),
  )
  return (
    <>
      <TableFilters filter={filter} onChange={setFilter} onClear={clearFilter} noun="watchlist" showStatus />
      {isFiltering(filter) && (
        <p className="filter-count muted" role="status">
          Showing {sorted.length} of {data.length}
        </p>
      )}
      {sorted.length === 0 ? (
        <p className="state state-empty">
          Nothing matches these filters.{' '}
          <button type="button" onClick={clearFilter}>
            Clear filters
          </button>
        </p>
      ) : (
        <div className="table-wrap">
          <table className="watchlist">
            <thead>
              <tr>
                <th scope="col">Company</th>
                <th scope="col">Market</th>
                <th scope="col">Status</th>
                <th scope="col" className="num">
                  Shares
                </th>
                <th scope="col" className="num">
                  Average price
                </th>
                <th scope="col">Notes</th>
                <th scope="col">
                  <span className="visually-hidden">Actions</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {sorted.map((item) => (
                <WatchlistRow key={item.id} item={item} />
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}

function WatchlistRow({ item }: { item: WatchlistItem }) {
  const update = useUpdateWatchlistItem()
  const remove = useRemoveFromWatchlist()
  const [editing, setEditing] = useState(false)
  const [status, setStatus] = useState<WatchlistStatus>(item.status)
  const [shares, setShares] = useState(item.shares?.toString() ?? '')
  const [costBasis, setCostBasis] = useState(item.costBasis?.toString() ?? '')
  const [costCurrency, setCostCurrency] = useState(item.costBasisCurrency ?? item.company.currency)
  const [notes, setNotes] = useState(item.notes ?? '')
  const currencies = item.company.market === 'UK' ? ['GBX', 'GBP'] : ['USD', 'GBP']
  // Trading 212 owns the holding: only the notes can change, so the rest is shown, not edited.
  const synced = item.source === 'TRADING212'

  async function save() {
    const owned = status === 'OWNED'
    await update.mutateAsync({
      id: item.id,
      status,
      shares: owned && shares ? Number(shares) : null,
      costBasis: owned && costBasis ? Number(costBasis) : null,
      costBasisCurrency: owned && costBasis ? costCurrency : null,
      notes: notes || null,
    })
    setEditing(false)
  }

  const { company } = item
  return (
    <tr className={`${item.status === 'OWNED' ? 'row-owned' : 'row-watching'}${editing ? ' editing' : ''}`}>
      <td className="company-name-cell">
        <Link to={`/company/${company.symbol}`} className="symbol">
          {company.symbol}
        </Link>{' '}
        <span className="muted">{company.name}</span>
      </td>
      <td className="muted" data-label="Market">
        {company.market === 'UK' ? 'London' : 'US'}
      </td>
      {editing && synced ? (
        <>
          <td className="cell-status">
            <HoldingBadges item={item} />
          </td>
          <td className="num" data-label="Shares">
            {item.shares?.toLocaleString('en-GB') ?? '–'}
          </td>
          <td className="num" data-label="Avg price">
            {item.costBasis === null ? '–' : formatPrice(item.costBasis, item.costBasisCurrency)}
          </td>
          <td className="cell-notes" data-label="Notes">
            <input aria-label="Notes" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </td>
          <td className="cell-actions">
            <button type="button" className="button-primary" onClick={save} disabled={update.isPending}>
              Save
            </button>
            <button type="button" onClick={() => setEditing(false)}>
              Cancel
            </button>
            {update.isError && (
              <span className="error" role="alert">
                {' '}
                {update.error.message}
              </span>
            )}
          </td>
        </>
      ) : editing ? (
        <>
          <td className="cell-status">
            <select aria-label="Status" value={status} onChange={(e) => setStatus(e.target.value as WatchlistStatus)}>
              <option value="OWNED">Owned</option>
              <option value="WATCHING">Watching</option>
            </select>
          </td>
          <td className="num" data-label="Shares">
            <input
              type="number"
              min="0"
              step="any"
              aria-label="Shares"
              value={shares}
              onChange={(e) => setShares(e.target.value)}
              disabled={status !== 'OWNED'}
            />
          </td>
          <td className="num" data-label="Avg price">
            <div className="price-input">
              <input
                type="number"
                min="0"
                step="any"
                aria-label="Average price"
                value={costBasis}
                onChange={(e) => setCostBasis(e.target.value)}
                disabled={status !== 'OWNED'}
              />
              <select
                aria-label="Price currency"
                value={costCurrency}
                onChange={(e) => setCostCurrency(e.target.value)}
                disabled={status !== 'OWNED'}
              >
                {currencies.map((c) => (
                  <option key={c} value={c}>
                    {currencyLabel(c)}
                  </option>
                ))}
              </select>
            </div>
          </td>
          <td className="cell-notes" data-label="Notes">
            <input aria-label="Notes" value={notes} onChange={(e) => setNotes(e.target.value)} />
          </td>
          <td className="cell-actions">
            <button type="button" className="button-primary" onClick={save} disabled={update.isPending}>
              Save
            </button>
            <button type="button" onClick={() => setEditing(false)}>
              Cancel
            </button>
            {update.isError && (
              <span className="error" role="alert">
                {' '}
                {update.error.message}
              </span>
            )}
          </td>
        </>
      ) : (
        <>
          <td className="cell-status">
            <HoldingBadges item={item} />
          </td>
          <td className="num" data-label="Shares">
            {item.shares?.toLocaleString('en-GB') ?? '–'}
          </td>
          <td className="num" data-label="Avg price">
            {item.costBasis === null ? '–' : formatPrice(item.costBasis, item.costBasisCurrency)}
          </td>
          <td className="cell-notes" data-label="Notes">
            {item.notes}
          </td>
          <td className="cell-actions">
            <button type="button" onClick={() => setEditing(true)}>
              Edit
            </button>
            {!synced && (
              <button
                type="button"
                className="button-danger"
                onClick={() => {
                  if (confirm(`Remove ${company.symbol} from your watchlist?`)) remove.mutate(item.id)
                }}
              >
                Remove
              </button>
            )}
          </td>
        </>
      )}
    </tr>
  )
}

function HoldingBadges({ item }: { item: WatchlistItem }) {
  return (
    <>
      <span className={`status-badge ${item.status === 'OWNED' ? 'owned' : 'watching'}`}>
        {item.status === 'OWNED' ? 'Owned' : 'Watching'}
      </span>
      {(item.company.assetType === 'ETF' || item.company.assetType === 'FUND') && (
        <>
          {' '}
          <span className="status-badge asset-type">{item.company.assetType === 'ETF' ? 'ETF' : 'Fund'}</span>
        </>
      )}
      {item.source === 'TRADING212' && (
        <>
          {' '}
          <span
            className="status-badge synced"
            title={`Synced from Trading 212${item.syncedAt ? ` at ${formatLondonTime(item.syncedAt)}` : ''}`}
          >
            T212
          </span>
        </>
      )}
    </>
  )
}
