import { useState, type FormEvent } from 'react'
import { useAddToWatchlist, useCompanySearch } from '../api/hooks'
import type { SearchResult, WatchlistStatus } from '../api/types'
import { useDebounced } from '../hooks/useDebounced'
import { currencyLabel } from '../lib/format'

/** Cost basis currencies offered per market; the first is the default. */
const COST_CURRENCIES: Record<SearchResult['market'], string[]> = {
  UK: ['GBX', 'GBP'],
  US: ['USD', 'GBP'],
}

/** Search London and US listings and add one as owned (with shares and cost) or watching. */
export function AddCompanyForm() {
  const [query, setQuery] = useState('')
  const debounced = useDebounced(query, 300)
  const search = useCompanySearch(debounced)
  const add = useAddToWatchlist()

  const [selected, setSelected] = useState<SearchResult | null>(null)
  const [status, setStatus] = useState<WatchlistStatus>('WATCHING')
  const [shares, setShares] = useState('')
  const [costBasis, setCostBasis] = useState('')
  const [costCurrency, setCostCurrency] = useState('GBX')

  function choose(result: SearchResult) {
    setSelected(result)
    setCostCurrency(COST_CURRENCIES[result.market][0])
    setQuery('')
  }

  function reset() {
    setSelected(null)
    setShares('')
    setCostBasis('')
    setStatus('WATCHING')
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!selected) return
    const owned = status === 'OWNED'
    await add.mutateAsync({
      symbol: selected.symbol,
      status,
      shares: owned && shares ? Number(shares) : null,
      costBasis: owned && costBasis ? Number(costBasis) : null,
      costBasisCurrency: owned && costBasis ? costCurrency : null,
      notes: null,
    })
    reset()
  }

  return (
    <section className="panel add-company" aria-labelledby="add-heading">
      <h2 id="add-heading" className="panel-title">
        Add a company
      </h2>
      {!selected && (
        <>
          <input
            type="search"
            placeholder="Search by name or symbol, e.g. Vodafone or VOD.L"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            aria-label="Search companies"
          />
          {search.isFetching && <p className="muted state-loading">Searching…</p>}
          {search.data && search.data.length === 0 && debounced.length >= 2 && (
            <p className="muted">No London or US listings found.</p>
          )}
          <ul className="search-results">
            {search.data?.map((r) => (
              <li key={r.symbol}>
                <button type="button" onClick={() => choose(r)}>
                  <strong>{r.symbol}</strong> {r.name}{' '}
                  <span className="muted">{r.market === 'UK' ? 'London' : 'US'}</span>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}

      {selected && (
        <form onSubmit={submit} className="add-form">
          <p className="add-selected">
            <strong className="symbol">{selected.symbol}</strong> {selected.name}{' '}
            <button type="button" className="button-quiet" onClick={reset}>
              Change
            </button>
          </p>
          <div className="segmented" role="radiogroup" aria-label="Status">
            <label>
              <input
                type="radio"
                name="status"
                checked={status === 'WATCHING'}
                onChange={() => setStatus('WATCHING')}
              />{' '}
              Watching
            </label>
            <label>
              <input type="radio" name="status" checked={status === 'OWNED'} onChange={() => setStatus('OWNED')} /> I
              own this
            </label>
          </div>
          {status === 'OWNED' && (
            <div className="holding-fields">
              <label className="field">
                Shares{' '}
                <input type="number" min="0" step="any" value={shares} onChange={(e) => setShares(e.target.value)} />
              </label>
              <label className="field">
                Average price paid{' '}
                <input
                  type="number"
                  min="0"
                  step="any"
                  value={costBasis}
                  onChange={(e) => setCostBasis(e.target.value)}
                />
              </label>
              <select
                value={costCurrency}
                onChange={(e) => setCostCurrency(e.target.value)}
                aria-label="Price currency"
              >
                {COST_CURRENCIES[selected.market].map((c) => (
                  <option key={c} value={c}>
                    {currencyLabel(c)}
                  </option>
                ))}
              </select>
            </div>
          )}
          <button type="submit" className="button-primary" disabled={add.isPending}>
            {add.isPending ? 'Adding…' : 'Add'}
          </button>
          {add.isError && (
            <p className="error form-error" role="alert">
              {add.error.message}
            </p>
          )}
        </form>
      )}
    </section>
  )
}
