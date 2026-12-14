import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import type { Market, WatchlistStatus } from '../api/types'
import { type AssetGroup, NO_FILTER, type TableFilter } from '../lib/holdings'

const KEYS = ['q', 'type', 'market', 'status'] as const

function oneOf<T extends string>(value: string | null, allowed: readonly T[]): T | null {
  const upper = value?.toUpperCase()
  return allowed.find((a) => a === upper) ?? null
}

function fromParams(params: URLSearchParams): TableFilter {
  return {
    q: params.get('q') ?? '',
    type: oneOf<AssetGroup>(params.get('type'), ['STOCK', 'FUND']),
    market: oneOf<Market>(params.get('market'), ['UK', 'US']),
    status: oneOf<WatchlistStatus>(params.get('status'), ['OWNED', 'WATCHING']),
  }
}

/**
 * Table filters, mirrored into the URL (?q=&type=&market=&status=) so they survive a reload and can be
 * linked to. State is the source of truth and the URL follows it: react-router's functional
 * setSearchParams sees a stale URL when two changes come close together (clear, then type).
 */
export function useTableFilter(): [TableFilter, (patch: Partial<TableFilter>) => void, () => void] {
  const [params, setParams] = useSearchParams()
  const [filter, setFilter] = useState(() => fromParams(params))
  // Runs after every URL change too, but only navigates when the URL doesn't already match.
  useEffect(() => {
    const next = new URLSearchParams(params)
    for (const key of KEYS) {
      const value = filter[key]
      if (value === null || value === '') next.delete(key)
      else next.set(key, key === 'q' ? value : value.toLowerCase())
    }
    if (next.toString() !== params.toString()) setParams(next, { replace: true })
  }, [filter, params, setParams])

  return [filter, (patch) => setFilter((f) => ({ ...f, ...patch })), () => setFilter(NO_FILTER)]
}
