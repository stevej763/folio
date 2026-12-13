import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiGet, apiSend, queryString } from './client'
import type {
  Company,
  FeedFilters,
  FeedPage,
  IndexQuote,
  Portfolio,
  Quote,
  SearchResult,
  WatchlistItem,
  WatchlistItemInput,
} from './types'

const MINUTE = 60_000

export const keys = {
  watchlist: ['watchlist'] as const,
  portfolio: ['portfolio'] as const,
  indices: ['indices'] as const,
  feed: (filters: FeedFilters) => ['feed', filters] as const,
  company: (symbol: string) => ['company', symbol] as const,
  quotes: (symbols: string[]) => ['quotes', symbols] as const,
  search: (q: string) => ['search', q] as const,
}

export function useWatchlist() {
  return useQuery({ queryKey: keys.watchlist, queryFn: () => apiGet<WatchlistItem[]>('/api/watchlist') })
}

/** After the watchlist changes, everything derived from it is stale. */
function useInvalidateWatchlist() {
  const client = useQueryClient()
  return () =>
    Promise.all([
      client.invalidateQueries({ queryKey: keys.watchlist }),
      client.invalidateQueries({ queryKey: keys.portfolio }),
      client.invalidateQueries({ queryKey: ['feed'] }),
    ])
}

export function useAddToWatchlist() {
  const invalidate = useInvalidateWatchlist()
  return useMutation({
    mutationFn: (input: WatchlistItemInput & { symbol: string }) =>
      apiSend<WatchlistItem>('POST', '/api/watchlist', input),
    onSuccess: invalidate,
  })
}

export function useUpdateWatchlistItem() {
  const invalidate = useInvalidateWatchlist()
  return useMutation({
    mutationFn: ({ id, ...input }: WatchlistItemInput & { id: number }) =>
      apiSend<WatchlistItem>('PUT', `/api/watchlist/${id}`, input),
    onSuccess: invalidate,
  })
}

export function useRemoveFromWatchlist() {
  const invalidate = useInvalidateWatchlist()
  return useMutation({
    mutationFn: (id: number) => apiSend<void>('DELETE', `/api/watchlist/${id}`),
    onSuccess: invalidate,
  })
}

export function useCompanySearch(q: string) {
  const query = q.trim()
  return useQuery({
    queryKey: keys.search(query),
    queryFn: () => apiGet<SearchResult[]>(`/api/companies/search${queryString({ q: query })}`),
    enabled: query.length >= 2,
    staleTime: 5 * MINUTE,
  })
}

export function useCompany(symbol: string) {
  return useQuery({
    queryKey: keys.company(symbol),
    queryFn: () => apiGet<Company>(`/api/companies/${encodeURIComponent(symbol)}`),
  })
}

export function useQuotes(symbols: string[]) {
  return useQuery({
    queryKey: keys.quotes(symbols),
    queryFn: () => apiGet<Record<string, Quote>>(`/api/quotes${queryString({ symbols: symbols.join(',') })}`),
    enabled: symbols.length > 0,
    refetchInterval: MINUTE,
  })
}

export function usePortfolio() {
  return useQuery({
    queryKey: keys.portfolio,
    queryFn: () => apiGet<Portfolio>('/api/portfolio'),
    refetchInterval: MINUTE,
  })
}

export function useIndices() {
  return useQuery({
    queryKey: keys.indices,
    queryFn: () => apiGet<IndexQuote[]>('/api/market/indices'),
    refetchInterval: MINUTE,
  })
}

export function useFeed(filters: FeedFilters) {
  return useInfiniteQuery({
    queryKey: keys.feed(filters),
    queryFn: ({ pageParam }) =>
      apiGet<FeedPage>(`/api/feed${queryString({ ...filters, cursor: pageParam })}`),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}
