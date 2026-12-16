import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { lastSynced } from '../lib/broker'
import { apiGet, apiSend, queryString } from './client'
import type {
  AssetType,
  BlockedPublisher,
  Company,
  FeedFilters,
  FeedPage,
  IndexQuote,
  IngestStatus,
  SummaryStatus,
  TriageStatus,
  AiSettings,
  Portfolio,
  Quote,
  SearchResult,
  Storage,
  Trading212Status,
  BrokerDividend,
  BrokerOrder,
  DividendSummary,
  Contributions,
  BankHolidayStatus,
  EmailKind,
  EmailPreview,
  EmailSettings,
  EmailSettingsInput,
  HistoryPoint,
  SnapshotOutcome,
  SnapshotStatus,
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
  ingestStatus: ['admin', 'ingest'] as const,
  storage: ['admin', 'storage'] as const,
  summaries: ['admin', 'summaries'] as const,
  triage: ['admin', 'triage'] as const,
  blocked: ['admin', 'blocked'] as const,
  trading212: ['trading212'] as const,
  broker: ['broker'] as const,
  brokerOrders: (symbol?: string) => ['broker', 'orders', symbol ?? 'all'] as const,
  brokerDividends: (symbol?: string) => ['broker', 'dividends', symbol ?? 'all'] as const,
  dividendSummary: ['broker', 'dividend-summary'] as const,
  history: ['history'] as const,
  portfolioHistory: (from?: string) => ['history', 'points', from ?? 'all'] as const,
  contributions: ['history', 'contributions'] as const,
  snapshotStatus: ['history', 'status'] as const,
  emailSettings: ['settings', 'email'] as const,
  aiSettings: ['settings', 'ai'] as const,
  bankHolidays: ['calendar', 'holidays'] as const,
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

/** Overrides a company's type, which moves it between the Stocks and ETFs & funds groups. */
export function useUpdateAssetType(symbol: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (assetType: AssetType) =>
      apiSend<Company>('PUT', `/api/companies/${encodeURIComponent(symbol)}/asset-type`, { assetType }),
    onSuccess: (company) => {
      client.setQueryData(keys.company(symbol), company)
      return Promise.all([
        client.invalidateQueries({ queryKey: keys.watchlist }),
        client.invalidateQueries({ queryKey: keys.portfolio }),
      ])
    },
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
    // The server answers from its price cache at once; poll quickly while it fetches missing prices.
    refetchInterval: (q) => (q.state.data?.pricesPending ? 2_000 : MINUTE),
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
    queryFn: ({ pageParam }) => apiGet<FeedPage>(`/api/feed${queryString({ ...filters, cursor: pageParam })}`),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })
}

export function useKeepArticle() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, keep }: { id: number; keep: boolean }) =>
      apiSend<void>(keep ? 'PUT' : 'DELETE', `/api/articles/${id}/keep`),
    onSuccess: () =>
      Promise.all([
        client.invalidateQueries({ queryKey: ['feed'] }),
        client.invalidateQueries({ queryKey: keys.storage }),
      ]),
  })
}

export function useIngestStatus() {
  return useQuery({
    queryKey: keys.ingestStatus,
    queryFn: () => apiGet<IngestStatus>('/api/admin/ingest/status'),
    refetchInterval: 15_000,
  })
}

export function useSummaryStatus() {
  return useQuery({
    queryKey: keys.summaries,
    queryFn: () => apiGet<SummaryStatus>('/api/admin/summaries'),
    refetchInterval: 15_000,
  })
}

export function useTriageStatus() {
  return useQuery({
    queryKey: keys.triage,
    queryFn: () => apiGet<TriageStatus>('/api/admin/triage'),
    refetchInterval: 15_000,
  })
}

export function useRunProvider() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (provider: string) => apiSend<unknown>('POST', `/api/admin/ingest/run${queryString({ provider })}`),
    // Runs happen in the background; check back shortly for the result.
    onSuccess: () => setTimeout(() => client.invalidateQueries({ queryKey: keys.ingestStatus }), 3_000),
  })
}

export function useStorage() {
  return useQuery({ queryKey: keys.storage, queryFn: () => apiGet<Storage>('/api/admin/storage') })
}

export function useBlockedPublishers() {
  return useQuery({
    queryKey: keys.blocked,
    queryFn: () => apiGet<BlockedPublisher[]>('/api/admin/blocked-publishers'),
  })
}

/** Blocking hides the publisher's stored articles at once, so the feed and ticker refresh too. */
function useInvalidateBlocklist() {
  const client = useQueryClient()
  return () =>
    Promise.all([
      client.invalidateQueries({ queryKey: keys.blocked }),
      client.invalidateQueries({ queryKey: keys.storage }),
      client.invalidateQueries({ queryKey: ['feed'] }),
    ])
}

export function useBlockPublisher() {
  const invalidate = useInvalidateBlocklist()
  return useMutation({
    mutationFn: (name: string) => apiSend<BlockedPublisher>('POST', '/api/admin/blocked-publishers', { name }),
    onSuccess: invalidate,
  })
}

export function useUnblockPublisher() {
  const invalidate = useInvalidateBlocklist()
  return useMutation({
    mutationFn: (id: number) => apiSend<void>('DELETE', `/api/admin/blocked-publishers/${id}`),
    onSuccess: invalidate,
  })
}

/**
 * Trading 212 sync state and account figures. Polls quickly while a sync runs; when a sync finishes,
 * the holdings it wrote are newer than anything cached, so those queries are refreshed.
 */
export function useTrading212Status() {
  const client = useQueryClient()
  const query = useQuery({
    queryKey: keys.trading212,
    queryFn: () => apiGet<Trading212Status>('/api/trading212/status'),
    refetchInterval: (q) => (q.state.data?.running ? 2_000 : MINUTE),
  })
  const synced = query.data?.accounts ? lastSynced(query.data) : null
  const seen = useRef<string | null | undefined>(undefined)
  useEffect(() => {
    if (seen.current !== undefined && synced !== seen.current) {
      void client.invalidateQueries({ queryKey: keys.watchlist })
      void client.invalidateQueries({ queryKey: keys.portfolio })
      void client.invalidateQueries({ queryKey: keys.broker })
      void client.invalidateQueries({ queryKey: keys.history })
    }
    seen.current = synced
  }, [client, synced])
  return query
}

export function useTrading212Sync() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: () => apiSend<{ status: string }>('POST', '/api/trading212/sync'),
    // The sync runs in the background: mark it running so the status polls quickly until it's done.
    onSuccess: () => {
      client.setQueryData<Trading212Status>(keys.trading212, (s) => (s ? { ...s, running: true } : s))
      setTimeout(() => client.invalidateQueries({ queryKey: keys.trading212 }), 1_500)
    },
  })
}

/** Filled Trading 212 orders, newest first: one company's, or the latest 100. */
export function useBrokerOrders(symbol?: string) {
  return useQuery({
    queryKey: keys.brokerOrders(symbol),
    queryFn: () => apiGet<BrokerOrder[]>(`/api/trading212/orders${queryString({ symbol })}`),
  })
}

/** Dividends paid, newest first: one company's, or all. */
export function useBrokerDividends(symbol?: string) {
  return useQuery({
    queryKey: keys.brokerDividends(symbol),
    queryFn: () => apiGet<BrokerDividend[]>(`/api/trading212/dividends${queryString({ symbol })}`),
  })
}

export function useDividendSummary() {
  return useQuery({
    queryKey: keys.dividendSummary,
    queryFn: () => apiGet<DividendSummary[]>('/api/trading212/dividends/summary'),
  })
}

/** Daily portfolio values from the nightly snapshots, oldest first; from is yyyy-mm-dd, or all history. */
export function usePortfolioHistory(from?: string) {
  return useQuery({
    queryKey: keys.portfolioHistory(from),
    queryFn: () => apiGet<HistoryPoint[]>(`/api/portfolio/history${queryString({ from })}`),
  })
}

/** Deposits and withdrawals, and the average paid in each month. */
export function useContributions() {
  return useQuery({
    queryKey: keys.contributions,
    queryFn: () => apiGet<Contributions>('/api/portfolio/contributions'),
  })
}

export function useSnapshotStatus() {
  return useQuery({
    queryKey: keys.snapshotStatus,
    queryFn: () => apiGet<SnapshotStatus>('/api/portfolio/history/status'),
  })
}

/** Takes today's snapshot now (syncing Trading 212 first). */
export function useTakeSnapshot() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: () => apiSend<SnapshotOutcome>('POST', '/api/portfolio/history/snapshot'),
    onSuccess: () => client.invalidateQueries({ queryKey: keys.history }),
  })
}

export function useEmailSettings() {
  return useQuery({ queryKey: keys.emailSettings, queryFn: () => apiGet<EmailSettings>('/api/settings/email') })
}

export function useSaveEmailSettings() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (input: EmailSettingsInput) => apiSend<EmailSettings>('PUT', '/api/settings/email', input),
    onSuccess: (saved) => client.setQueryData(keys.emailSettings, saved),
  })
}

export function useAiSettings() {
  return useQuery({ queryKey: keys.aiSettings, queryFn: () => apiGet<AiSettings>('/api/settings/ai') })
}

export function useSaveAiSettings() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (input: Partial<Pick<AiSettings, 'filingSummaries' | 'newsTriage'>>) =>
      apiSend<AiSettings>('PUT', '/api/settings/ai', input),
    onSuccess: (saved) => {
      client.setQueryData(keys.aiSettings, saved)
      // The Status page's blocks, and the feed's waiting-for-rating icons, depend on the switches.
      void client.invalidateQueries({ queryKey: keys.summaries })
      void client.invalidateQueries({ queryKey: keys.triage })
      void client.invalidateQueries({ queryKey: ['feed'] })
    },
  })
}

/** Sends today's email of one kind to the saved recipient now. */
export function useSendTestEmail() {
  return useMutation({
    mutationFn: (kind: EmailKind) => apiSend<void>('POST', `/api/settings/email/test?kind=${kind.toLowerCase()}`),
  })
}

/** Today's email of one kind as it would be sent, fetched on demand (a fresh copy each time). */
export function useEmailPreview() {
  return useMutation({
    mutationFn: (kind: EmailKind) => apiGet<EmailPreview>(`/api/settings/email/preview?kind=${kind.toLowerCase()}`),
  })
}

export function useBankHolidays() {
  return useQuery({
    queryKey: keys.bankHolidays,
    queryFn: () => apiGet<BankHolidayStatus>('/api/calendar/holidays/status'),
  })
}

/** Syncs the bank holidays from GOV.UK now. */
export function useSyncBankHolidays() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: () => apiSend<BankHolidayStatus>('POST', '/api/calendar/holidays/sync'),
    onSuccess: (status) => client.setQueryData(keys.bankHolidays, status),
  })
}
