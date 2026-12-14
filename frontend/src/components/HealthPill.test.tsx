import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { IngestStatus, Trading212Status } from '../api/types'
import { HealthPill } from './HealthPill'

const broker: Trading212Status = { configured: false, running: false, accounts: [], unmapped: [] }
const run = (failures: number) => ({
  provider: 'p', startedAt: '2026-12-14T08:00:00Z', finishedAt: '2026-12-14T08:01:00Z',
  targets: 1, fetched: 1, created: 0, duplicates: 0, irrelevant: 0, blocked: 0, failures,
})

function serve(ingest: IngestStatus | null) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => {
      if (url.includes('trading212')) return new Response(JSON.stringify(broker))
      return ingest ? new Response(JSON.stringify(ingest)) : new Response(null, { status: 500 })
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
  it('reads "Status" when every source is fine, and marks the Status page as current', async () => {
    serve({ providers: [{ name: 'a', kind: 'FILINGS', enabled: true, pausedUntil: null, lastRun: run(0) }], cursors: [] })
    renderPill('/status')
    const link = await screen.findByRole('link', { name: 'Status' })
    await vi.waitFor(() => expect(link).toHaveAttribute('data-level', 'ok'))
    expect(link).toHaveAttribute('href', '/status')
    expect(link).toHaveAttribute('aria-current', 'page')
  })

  it('counts sources that need attention', async () => {
    serve({
      providers: [
        { name: 'a', kind: 'FILINGS', enabled: true, pausedUntil: null, lastRun: run(2) },
        { name: 'b', kind: 'FEED_NEWS', enabled: true, pausedUntil: '2026-12-14T09:00:00Z', lastRun: run(0) },
      ],
      cursors: [],
    })
    renderPill()
    const link = await screen.findByRole('link', { name: 'Status: 2 sources need attention' })
    expect(link).toHaveAttribute('data-level', 'error')
    expect(link).toHaveTextContent('2 sources need attention')
  })

  it('is red when the status itself cannot be loaded', async () => {
    serve(null)
    renderPill()
    const link = await screen.findByRole('link', { name: 'Status unavailable' })
    expect(link).toHaveAttribute('data-level', 'error')
  })
})
