import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { EmailSettings, IngestStatus, Trading212Status } from '../api/types'
import { HealthPill } from './HealthPill'

const broker: Trading212Status = {
  configured: false,
  running: false,
  accounts: [],
  unmapped: [],
}
const run = (failures: number) => ({
  provider: 'p',
  startedAt: '2026-12-14T08:00:00Z',
  finishedAt: '2026-12-14T08:01:00Z',
  targets: 1,
  fetched: 1,
  created: 0,
  duplicates: 0,
  irrelevant: 0,
  blocked: 0,
  failures,
})

const email: EmailSettings = {
  enabled: true,
  recipient: 'me@example.com',
  sendTime: '07:30',
  mailConfigured: true,
  from: 'folio@example.com',
  lastSentOn: '2026-12-11',
  lastAttemptAt: '2026-12-14T07:30:00Z',
  lastError: null,
  roundups: [],
  whatHappened: false,
  aiAvailable: true,
}

function serve(ingest: IngestStatus | null, emailSettings: EmailSettings = email) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => {
      if (url.includes('trading212')) return new Response(JSON.stringify(broker))
      if (url.includes('/settings/email')) return new Response(JSON.stringify(emailSettings))
      if (url.includes('/ingest/status')) {
        return ingest ? new Response(JSON.stringify(ingest)) : new Response(null, { status: 500 })
      }
      return new Response(null, { status: 404 })
    }),
  )
}

function renderPill(path = '/') {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <HealthPill />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('HealthPill', () => {
  it('reads "All running" when nothing needs fixing, and marks the Status page as current', async () => {
    serve({
      providers: [
        {
          name: 'a',
          kind: 'FILINGS',
          enabled: true,
          pausedUntil: null,
          lastRun: run(0),
        },
      ],
      cursors: [],
    })
    renderPill('/status')
    const link = await screen.findByRole('link', {
      name: 'Status: all running',
    })
    await vi.waitFor(() => expect(link).toHaveAttribute('data-level', 'ok'))
    expect(link).toHaveAttribute('href', '/status')
    expect(link).toHaveAttribute('aria-current', 'page')
  })

  it('does not count a rate-limited source', async () => {
    serve({
      providers: [
        {
          name: 'a',
          kind: 'FEED_NEWS',
          enabled: true,
          pausedUntil: '2026-12-14T09:00:00Z',
          lastRun: run(0),
        },
      ],
      cursors: [],
    })
    renderPill()
    const link = await screen.findByRole('link', {
      name: 'Status: all running',
    })
    expect(link).toHaveAttribute('data-level', 'ok')
    expect(link).toHaveTextContent('All running')
  })

  it('counts what the user can fix', async () => {
    serve({
      providers: [
        {
          name: 'a',
          kind: 'FILINGS',
          enabled: true,
          pausedUntil: null,
          lastRun: run(2),
        },
        {
          name: 'b',
          kind: 'FEED_NEWS',
          enabled: true,
          pausedUntil: '2026-12-14T09:00:00Z',
          lastRun: run(0),
        },
      ],
      cursors: [],
    })
    renderPill()
    const link = await screen.findByRole('link', { name: 'Status: 1 to fix' })
    expect(link).toHaveAttribute('data-level', 'error')
    expect(link).toHaveTextContent('1 to fix')
  })

  it('counts a failed daily email', async () => {
    serve(
      {
        providers: [
          {
            name: 'a',
            kind: 'FILINGS',
            enabled: true,
            pausedUntil: null,
            lastRun: run(0),
          },
        ],
        cursors: [],
      },
      { ...email, lastError: '535 Authentication failed' },
    )
    renderPill()
    const link = await screen.findByRole('link', { name: 'Status: 1 to fix' })
    expect(link).toHaveAttribute('data-level', 'error')
  })

  it('counts a failed round-up', async () => {
    const weekly = {
      kind: 'WEEKLY' as const,
      enabled: true,
      lastSentOn: null,
      lastAttemptAt: null,
      lastError: '421',
    }
    serve(
      {
        providers: [
          {
            name: 'a',
            kind: 'FILINGS',
            enabled: true,
            pausedUntil: null,
            lastRun: run(0),
          },
        ],
        cursors: [],
      },
      { ...email, roundups: [weekly] },
    )
    renderPill()
    const link = await screen.findByRole('link', { name: 'Status: 1 to fix' })
    expect(link).toHaveAttribute('data-level', 'error')
  })

  it('is red when the status itself cannot be loaded', async () => {
    serve(null)
    renderPill()
    const link = await screen.findByRole('link', {
      name: 'Status: unavailable',
    })
    expect(link).toHaveAttribute('data-level', 'error')
  })
})
