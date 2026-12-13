import { useState } from 'react'
import { Link } from 'react-router'
import { useRemoveFromWatchlist, useUpdateWatchlistItem, useWatchlist } from '../api/hooks'
import type { WatchlistItem, WatchlistStatus } from '../api/types'
import { currencyLabel, formatPrice } from '../lib/format'

export function WatchlistTable() {
  const { data, isPending, isError } = useWatchlist()
  if (isPending) return <p>Loading…</p>
  if (isError) return <p>Could not load the watchlist.</p>
  if (data.length === 0) return <p>Your watchlist is empty.</p>
  return (
    <table className="watchlist">
      <thead>
        <tr>
          <th>Company</th>
          <th>Market</th>
          <th>Status</th>
          <th>Shares</th>
          <th>Average price</th>
          <th>Notes</th>
          <th />
        </tr>
      </thead>
      <tbody>
        {data.map((item) => (
          <WatchlistRow key={item.id} item={item} />
        ))}
      </tbody>
    </table>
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
    <tr>
      <td>
        <Link to={`/company/${company.symbol}`}>{company.symbol}</Link> <span className="muted">{company.name}</span>
      </td>
      <td>{company.market === 'UK' ? 'London' : 'US'}</td>
      {editing ? (
        <>
          <td>
            <select value={status} onChange={(e) => setStatus(e.target.value as WatchlistStatus)}>
              <option value="OWNED">Owned</option>
              <option value="WATCHING">Watching</option>
            </select>
          </td>
          <td>
            <input type="number" min="0" step="any" value={shares} onChange={(e) => setShares(e.target.value)} disabled={status !== 'OWNED'} />
          </td>
          <td>
            <input type="number" min="0" step="any" value={costBasis} onChange={(e) => setCostBasis(e.target.value)} disabled={status !== 'OWNED'} />
            <select value={costCurrency} onChange={(e) => setCostCurrency(e.target.value)} disabled={status !== 'OWNED'}>
              {currencies.map((c) => (
                <option key={c} value={c}>
                  {currencyLabel(c)}
                </option>
              ))}
            </select>
          </td>
          <td>
            <input value={notes} onChange={(e) => setNotes(e.target.value)} />
          </td>
          <td>
            <button type="button" onClick={save} disabled={update.isPending}>
              Save
            </button>
            <button type="button" onClick={() => setEditing(false)}>
              Cancel
            </button>
            {update.isError && <span className="error">{update.error.message}</span>}
          </td>
        </>
      ) : (
        <>
          <td>{item.status === 'OWNED' ? 'Owned' : 'Watching'}</td>
          <td>{item.shares?.toLocaleString('en-GB') ?? '–'}</td>
          <td>{item.costBasis === null ? '–' : formatPrice(item.costBasis, item.costBasisCurrency)}</td>
          <td>{item.notes}</td>
          <td>
            <button type="button" onClick={() => setEditing(true)}>
              Edit
            </button>
            <button
              type="button"
              onClick={() => {
                if (confirm(`Remove ${company.symbol} from your watchlist?`)) remove.mutate(item.id)
              }}
            >
              Remove
            </button>
          </td>
        </>
      )}
    </tr>
  )
}
