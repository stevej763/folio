import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { MemoryRouter } from 'react-router'
import type {
  BankHolidayStatus,
  EmailSettings,
  IngestStatus,
  Storage,
  SummaryStatus,
  Trading212Status,
  TriageStatus,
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

const aiToday = {
  filingCap: 200,
  tokenCap: 200_000,
  inputTokens: 12_000,
  outputTokens: 6_400,
  estimatedCostUsd: 0.2134,
}
const summaries: SummaryStatus = {
  enabled: true,
  configured: true,
  model: 'claude-sonnet',
  pending: 3,
  done: 20,
  skipped: 2,
  failed: 1,
  lastError: null,
  pausedUntil: null,
  today: { ...aiToday, filings: 40 },
}
const triage: TriageStatus = {
  enabled: true,
  configured: true,
  model: 'claude-sonnet',
  pending: 1200,
  lastError: null,
  pausedUntil: null,
  today: { ...aiToday, calls: 4, articles: 80 },
}

/** Everything fine: no source erroring, nothing failing to send or sync. */
const quiet = {
  ingest: { providers: status.providers.filter((p) => p.name === 'yahoo-rss'), cursors: [] } satisfies IngestStatus,
  broker: {
    ...trading212,
    accounts: [{ ...trading212.accounts[0]!, orders: { lastSyncedAt: now, lastError: null, count: 1 } }],
  },
  email: { ...email, lastError: null, roundups: email.roundups.map((r) => ({ ...r, lastError: null })) },
}

function stubServer(overrides: Record<string, unknown> = {}) {
  const routes: Record<string, unknown> = {
    '/api/admin/ingest/status': status,
    '/api/admin/storage': storage,
    '/api/trading212/status': trading212,
    '/api/portfolio/history/status': { latest: '2026-12-13', days: 3, lastRun: null },
    '/api/settings/email': email,
    '/api/calendar/holidays/status': holidays,
    '/api/admin/summaries': summaries,
    '/api/admin/triage': triage,
    ...overrides,
  }
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (method !== 'GET') return new Response('{}', { status: 202 })
    return url in routes ? new Response(JSON.stringify(routes[url])) : new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderStatus(path = '/status') {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <StatusPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** A status card, by its heading. */
async function card(name: string) {
  return (await screen.findByRole('heading', { name })).closest('section')!
}

afterEach(() => vi.unstubAllGlobals())

describe('StatusPage', () => {
  it('links to Settings and says when it last checked', async () => {
    stubServer()
    renderStatus()

    expect(screen.getByRole('link', { name: 'Settings' })).toHaveAttribute('href', '/settings')
    expect(await screen.findByText(/^Checked (just now|\d+ min ago)$/)).toBeInTheDocument()
  })

  it('shows broker sync without the figures the Dashboard already shows', async () => {
    stubServer()
    renderStatus()

    const broker = await card('Broker sync')
    const row = within(broker).getByText('Stocks ISA').closest('tr')!.textContent ?? ''
    expect(row).toContain('Errors')
    expect(row).toContain('7')
    expect(broker).toHaveTextContent('Orders: API key lacks a permission')
    for (const dropped of ['Invested', 'Cash', 'Total', 'History']) {
      expect(within(broker).queryByRole('columnheader', { name: dropped })).not.toBeInTheDocument()
    }
    expect(broker).not.toHaveTextContent('£1,310.55')
    expect(within(broker).getByText('1 holding not matched to a listing')).toBeInTheDocument()
    expect(within(broker).getByText('SAPd_EQ')).toBeInTheDocument()
    expect(within(broker).getByRole('button', { name: 'Sync now' })).toBeEnabled()
  })

  it('shows each email’s state, last send and next send, and links to Email settings', async () => {
    stubServer()
    renderStatus()

    const panel = await card('Emails')
    const rows = within(panel)
      .getAllByRole('row')
      .map((r) => r.textContent ?? '')
    expect(rows.find((r) => r.startsWith('Daily update'))).toContain('Failing')
    expect(rows.find((r) => r.startsWith('Weekly round-up'))).toContain('OK')
    expect(rows.find((r) => r.startsWith('Weekly round-up'))).toContain('Sat 12 Dec')
    expect(rows.find((r) => r.startsWith('End of year review'))).toContain('Off')
    expect(panel).toHaveTextContent('535 Authentication failed')
    expect(panel).toHaveTextContent('421 Try later')
    expect(panel).toHaveTextContent('A failed send is tried again every 15 minutes')
    expect(within(panel).getByRole('link', { name: 'Email settings ›' })).toHaveAttribute('href', '/settings#email')
  })

  it('lists the enabled sources, errors first, and merges the failing companies into Sources', async () => {
    stubServer()
    renderStatus()

    const sources = await card('Sources')
    await within(sources).findByText('yahoo-rss')
    const rows = within(sources)
      .getAllByRole('row')
      .map((r) => r.textContent ?? '')
    const names = rows.slice(1).map((r) => r.split(/[A-Z]/)[0])
    expect(names.indexOf('fca-rns')).toBeLessThan(names.indexOf('yahoo-rss'))
    expect(rows.find((r) => r.startsWith('yahoo-rss'))).toContain('OK')
    expect(rows.find((r) => r.startsWith('google-news'))).toContain('Rate limited')
    expect(rows.find((r) => r.startsWith('google-news'))).toContain('resumes')
    expect(rows.find((r) => r.startsWith('fca-rns'))).toContain('Errors')
    expect(rows.find((r) => r.startsWith('companies-house'))).toBeUndefined()
    expect(sources).toHaveTextContent('1 source is off: companies-house.')
    expect(within(sources).getByText('1 error')).toBeInTheDocument()
    expect(within(sources).getByText('1 rate limited')).toBeInTheDocument()

    expect(within(sources).getByText('fca-rns: 1 company failing')).toBeInTheDocument()
    expect(within(sources).getByText('HTTP 503 Service Unavailable')).toBeInTheDocument()
  })

  it('hides the detailed counts until Show all counts is pressed', async () => {
    stubServer()
    renderStatus()

    const sources = await card('Sources')
    await within(sources).findByText('yahoo-rss')
    expect(within(sources).queryByRole('columnheader', { name: 'Duplicates' })).not.toBeInTheDocument()
    expect(within(sources).getByRole('columnheader', { name: 'New' })).toBeInTheDocument()

    fireEvent.click(within(sources).getByRole('button', { name: 'Show all counts' }))
    for (const name of ['Companies', 'Fetched', 'Duplicates', 'Not relevant', 'Blocked']) {
      expect(within(sources).getByRole('columnheader', { name })).toBeInTheDocument()
    }
    fireEvent.click(within(sources).getByRole('button', { name: 'Show fewer counts' }))
    expect(within(sources).queryByRole('columnheader', { name: 'Fetched' })).not.toBeInTheDocument()
  })

  it('opens with the counts showing when the URL says so', async () => {
    stubServer()
    renderStatus('/status?counts=all')

    const sources = await card('Sources')
    expect(await within(sources).findByRole('columnheader', { name: 'Blocked' })).toBeInTheDocument()
  })

  it('shows the AI features with today’s use and cost', async () => {
    stubServer({ '/api/admin/triage': { ...triage, enabled: false } })
    renderStatus()

    const ai = await card('AI')
    const summariesRow = within(ai).getByText('Filing summaries', { selector: 'th' }).closest('tr')!
    expect(summariesRow).toHaveTextContent('40 / 200 filings')
    expect(summariesRow).toHaveTextContent('$0.21')
    expect(within(ai).getByText('News triage', { selector: 'th' }).closest('tr')).toHaveTextContent('Off')
    expect(within(ai).getByRole('link', { name: 'Switch on in Settings' })).toHaveAttribute('href', '/settings#ai')
    expect(ai).toHaveTextContent('Filing summaries: 20 done, 2 skipped, 1 failed.')
    expect(within(ai).getByRole('link', { name: 'AI settings ›' })).toHaveAttribute('href', '/settings#ai')
  })

  it('shows the background jobs and what is stored', async () => {
    stubServer()
    renderStatus()

    const jobs = await card('Background jobs')
    expect(await within(jobs).findByText('Portfolio snapshot')).toBeInTheDocument()
    expect(within(jobs).getByText('Bank holidays')).toBeInTheDocument()
    expect(within(jobs).getByText('Article clean-up')).toBeInTheDocument()
    expect(jobs).toHaveTextContent('42 deleted')
    expect(jobs).toHaveTextContent('Stored: 1,234 articles (7 kept), 88 filings.')
    expect(screen.queryByRole('heading', { name: 'Stored data' })).not.toBeInTheDocument()
  })

  it('runs a source from its row', async () => {
    const fetchMock = stubServer()
    renderStatus()

    const sources = await card('Sources')
    await within(sources).findByText('yahoo-rss')
    const yahooRow = within(sources)
      .getAllByRole('row')
      .find((r) => r.textContent?.startsWith('yahoo-rss'))!
    fireEvent.click(within(yahooRow).getByRole('button', { name: 'Run now' }))

    await vi.waitFor(() => {
      const calls = fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url}`)
      expect(calls).toContain('POST /api/admin/ingest/run?provider=yahoo-rss')
    })
  })

  it('has no forms and no blocklist', async () => {
    stubServer()
    renderStatus()

    await card('Sources')
    expect(screen.queryByLabelText('Publisher to block')).not.toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })
})

describe('To fix', () => {
  it('lists an erroring source and an AI pause, but not a rate limit', async () => {
    stubServer({
      '/api/admin/summaries': { ...summaries, pausedUntil: '2026-12-14T09:30:00Z' },
    })
    renderStatus()

    const toFix = (await screen.findByRole('heading', { name: /^To fix \(\d+\)$/ })).closest('section')!
    expect(toFix).toHaveTextContent('fca-rns')
    expect(toFix).toHaveTextContent('1 company failing to fetch')
    expect(toFix).toHaveTextContent('Filing summaries')
    expect(within(toFix).getByRole('link', { name: 'AI settings ›' })).toHaveAttribute('href', '/settings#ai')
    expect(within(toFix).getByRole('button', { name: 'Run now' })).toBeEnabled()
    expect(within(toFix).getByRole('button', { name: 'Sync now' })).toBeEnabled()
    expect(within(toFix).getByRole('link', { name: 'Details' })).toHaveAttribute('href', '#sources')
    expect(toFix.querySelector('.to-fix-list')).not.toHaveTextContent('google-news')
    // The footer says rate limits are left out, and when google-news resumes.
    expect(toFix).toHaveTextContent(
      'Rate limits clear on their own, so they are not listed here. google-news resumes at',
    )
  })

  it('runs the failing source from its row', async () => {
    const fetchMock = stubServer()
    renderStatus()

    const toFix = (await screen.findByRole('heading', { name: /^To fix/ })).closest('section')!
    fireEvent.click(within(toFix).getByRole('button', { name: 'Run now' }))
    await vi.waitFor(() => {
      expect(fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url}`)).toContain(
        'POST /api/admin/ingest/run?provider=fca-rns',
      )
    })
  })

  it('collapses to one line when nothing needs fixing', async () => {
    stubServer({
      '/api/admin/ingest/status': quiet.ingest,
      '/api/trading212/status': quiet.broker,
      '/api/settings/email': quiet.email,
    })
    renderStatus()

    expect(await screen.findByText('Everything is running.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: /^To fix/ })).not.toBeInTheDocument()
  })

  it('lists the rate-limited sources together when there are several', async () => {
    const limited = (name: string, pausedUntil: string) => ({
      name,
      kind: 'COMPANY_NEWS' as const,
      enabled: true,
      pausedUntil,
      lastRun: run(),
    })
    stubServer({
      '/api/admin/ingest/status': {
        providers: [limited('google-news', '2099-01-01T12:30:00Z'), limited('yahoo-rss', '2099-01-01T12:45:00Z')],
        cursors: [],
      },
      '/api/trading212/status': quiet.broker,
      '/api/settings/email': quiet.email,
    })
    renderStatus()

    expect(await screen.findByText(/google-news and yahoo-rss resume by 12:45\./)).toBeInTheDocument()
    expect(screen.getByText('Everything is running.')).toBeInTheDocument()
  })
})
