import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router'
import type {
  BankHolidayStatus,
  BlockedPublisher,
  EmailSettings,
  IngestStatus,
  Storage,
  Trading212Status,
} from '../api/types'
import { StatusPage } from './StatusPage'

const now = new Date().toISOString()
const run = (overrides = {}) => ({
  provider: 'x',
  startedAt: now,
  finishedAt: now,
  targets: 3,
  fetched: 20,
  created: 4,
  duplicates: 10,
  irrelevant: 5,
  blocked: 1,
  failures: 0,
  ...overrides,
})

const status: IngestStatus = {
  providers: [
    { name: 'yahoo-rss', kind: 'COMPANY_NEWS', enabled: true, pausedUntil: null, lastRun: run() },
    {
      name: 'google-news',
      kind: 'COMPANY_NEWS',
      enabled: true,
      pausedUntil: '2026-12-13T17:00:00Z',
      lastRun: run({ failures: 1 }),
    },
    { name: 'companies-house', kind: 'FILINGS', enabled: false, pausedUntil: null, lastRun: null },
    { name: 'fca-rns', kind: 'FILINGS', enabled: true, pausedUntil: null, lastRun: run({ failures: 2 }) },
  ],
  cursors: [
    {
      provider: 'fca-rns',
      symbol: 'VOD.L',
      lastFetchedAt: now,
      lastSuccessAt: null,
      lastError: 'HTTP 503 Service Unavailable',
    },
    { provider: 'yahoo-rss', symbol: 'VOD.L', lastFetchedAt: now, lastSuccessAt: now, lastError: null },
  ],
}
const storage: Storage = {
  articles: 1234,
  keptArticles: 7,
  filings: 88,
  oldestArticle: '2026-06-14T08:00:00Z',
  blockedArticlesStored: 3,
  retention: { months: 6, cutoff: '2026-06-13T12:00:00Z', lastRun: { at: now, cutoff: now, deleted: 42 } },
}
const blocked: BlockedPublisher[] = [{ id: 1, name: 'StockInvest.us', blockedAt: now }]
const trading212: Trading212Status = {
  configured: true,
  running: false,
  accounts: [
    {
      account: 'ISA',
      lastSyncedAt: now,
      lastAttemptAt: now,
      lastError: null,
      positions: 7,
      figures: {
        currency: 'GBP',
        totalValue: 1310.55,
        cashAvailable: 250.4,
        cashInPies: 0,
        cashReserved: 10,
        investedValue: 1050.15,
        investedCost: 980,
        realisedProfitLoss: 42.1,
        unrealisedProfitLoss: 70.15,
        asOf: now,
      },
      orders: { lastSyncedAt: now, lastError: 'API key lacks a permission (403): history:orders', count: 0 },
      dividends: { lastSyncedAt: now, lastError: null, count: 12 },
      transactions: { lastSyncedAt: now, lastError: null, count: 5 },
    },
  ],
  unmapped: [{ ticker: 'SAPd_EQ', name: 'SAP', isin: 'DE0007164600' }],
}

const email: EmailSettings = {
  enabled: true,
  recipient: 'me@example.com',
  sendTime: '07:30',
  mailConfigured: true,
  from: 'folio@example.com',
  lastSentOn: '2026-12-11',
  lastAttemptAt: '2026-12-14T07:45:00Z',
  lastError: '535 Authentication failed',
  whatHappened: false,
  aiAvailable: true,
  roundups: [
    { kind: 'WEEKLY', enabled: true, lastSentOn: '2026-12-12', lastAttemptAt: null, lastError: null },
    {
      kind: 'MONTHLY',
      enabled: true,
      lastSentOn: null,
      lastAttemptAt: '2026-12-01T07:30:00Z',
      lastError: '421 Try later',
    },
    { kind: 'YEARLY', enabled: false, lastSentOn: null, lastAttemptAt: null, lastError: null },
  ],
}
const holidays: BankHolidayStatus = {
  known: 75,
  next: { day: '2026-12-25', title: 'Christmas Day' },
  knownUntil: '2029-12-26',
  lastSync: { at: now, saved: 75, error: null },
}

function stubServer() {
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (method !== 'GET')
      return new Response(method === 'DELETE' ? null : '{}', { status: method === 'DELETE' ? 204 : 202 })
    const body = url.startsWith('/api/admin/ingest/status')
      ? status
      : url === '/api/admin/storage'
        ? storage
        : url === '/api/trading212/status'
          ? trading212
          : url === '/api/portfolio/history/status'
            ? { latest: '2026-12-13', days: 3, lastRun: null }
            : url === '/api/settings/email'
              ? email
              : url === '/api/calendar/holidays/status'
                ? holidays
                : blocked
    return new Response(JSON.stringify(body), { status: 200 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

afterEach(() => vi.unstubAllGlobals())

describe('StatusPage', () => {
  it('shows the Trading 212 account, its figures and unmatched holdings', async () => {
    stubServer()
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <StatusPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    const broker = (await screen.findByRole('heading', { name: 'Trading 212' })).parentElement!
    const row = within(broker).getByText('Stocks ISA').closest('tr')!.textContent ?? ''
    expect(row).toContain('Errors')
    expect(row).toContain('0 orders, 12 dividends')
    expect(row).toContain('Orders: API key lacks a permission')
    expect(row).toContain('£250.40')
    expect(row).toContain('£1,310.55')
    expect(within(broker).getByText('SAPd_EQ')).toBeInTheDocument()
    expect(within(broker).getByRole('button', { name: 'Sync now' })).toBeEnabled()
  })

  it('shows when each email failed, and the bank holidays the daily one skips', async () => {
    stubServer()
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <StatusPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    const panel = (await screen.findByRole('heading', { name: 'Emails' })).parentElement!
    const failing = await within(panel).findAllByText('Failing')
    expect(failing).toHaveLength(2)
    expect(failing[0]).toHaveAttribute('data-state', 'errors')
    expect(panel).toHaveTextContent(
      'Weekly round-upOK Saturday mornings: the week against the week before; last sent Sat 12 Dec',
    )
    expect(panel).toHaveTextContent('421 Try later')
    expect(panel).toHaveTextContent('End of year reviewOff')
    expect(panel).toHaveTextContent('Weekdays at 07:30 to me@example.com, except bank holidays')
    expect(panel).toHaveTextContent('Last sentFri 11 Dec')
    expect(panel).toHaveTextContent('535 Authentication failed')
    expect(
      await within(panel).findByText(/next is Christmas Day, Fri 25 Dec; known until 26 Dec 2029/),
    ).toBeInTheDocument()
    expect(within(panel).getByRole('link', { name: 'Account' })).toHaveAttribute('href', '/account#email')
    expect(within(panel).getByRole('button', { name: 'Sync bank holidays' })).toBeEnabled()
  })

  it('shows each source state, failing companies, storage and the blocklist', async () => {
    stubServer()
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <StatusPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    await screen.findByText('yahoo-rss')
    const rows = screen.getAllByRole('row').map((r) => r.textContent ?? '')
    expect(rows.find((r) => r.startsWith('yahoo-rss'))).toContain('OK')
    expect(rows.find((r) => r.startsWith('google-news'))).toContain('Paused until')
    expect(rows.find((r) => r.startsWith('companies-house'))).toContain('Off (not configured)')
    expect(rows.find((r) => r.startsWith('fca-rns'))).toContain('Errors')

    const problems = screen.getByRole('heading', { name: 'Problems' }).parentElement!
    expect(within(problems).getByText('HTTP 503 Service Unavailable')).toBeInTheDocument()
    expect(within(problems).queryByText('yahoo-rss')).not.toBeInTheDocument()

    expect(await screen.findByText('1,234 (7 kept)')).toBeInTheDocument()
    expect(screen.getByText(/42 deleted/)).toBeInTheDocument()
    expect(screen.getByText('StockInvest.us')).toBeInTheDocument()
  })

  it('runs a source and blocks a publisher', async () => {
    const fetchMock = stubServer()
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <StatusPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    await screen.findByText('yahoo-rss')
    const yahooRow = screen.getAllByRole('row').find((r) => r.textContent?.startsWith('yahoo-rss'))!
    fireEvent.click(within(yahooRow).getByRole('button', { name: 'Run now' }))
    const offRow = screen.getAllByRole('row').find((r) => r.textContent?.startsWith('companies-house'))!
    expect(within(offRow).getByRole('button', { name: 'Run now' })).toBeDisabled()

    fireEvent.change(screen.getByLabelText('Publisher to block'), { target: { value: 'Traders Union' } })
    fireEvent.click(screen.getByRole('button', { name: 'Block' }))

    await vi.waitFor(() => {
      const calls = fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url} ${init?.body ?? ''}`)
      expect(calls).toContain('POST /api/admin/ingest/run?provider=yahoo-rss ')
      expect(calls).toContain('POST /api/admin/blocked-publishers {"name":"Traders Union"}')
    })
  })
})
