import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import type { ReactNode } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { BrokerAccountStatus, Trading212Status } from '../api/types'
import { BrokerSyncBar, SyncErrors } from './BrokerSyncBar'

const history = { lastSyncedAt: null, lastError: null, count: 0 }
const account = (lastError: string | null): BrokerAccountStatus => ({
  account: 'ISA',
  lastSyncedAt: new Date(Date.now() - 4 * 60_000).toISOString(),
  lastAttemptAt: null,
  lastError,
  positions: 3,
  figures: null,
  orders: history,
  dividends: history,
  transactions: history,
})

function serve(lastError: string | null) {
  const status: Trading212Status = { configured: true, running: false, accounts: [account(lastError)], unmapped: [] }
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(JSON.stringify(status))),
  )
}

function renderWith(node: ReactNode) {
  render(<QueryClientProvider client={new QueryClient()}>{node}</QueryClientProvider>)
}

afterEach(() => vi.unstubAllGlobals())

describe('BrokerSyncBar', () => {
  it('in the title bar: the source, when it synced and Sync now, but not errors', async () => {
    serve('HTTP 401 Unauthorized')
    renderWith(<BrokerSyncBar variant="title" />)

    expect(await screen.findByText('Trading 212 · Stocks ISA')).toBeInTheDocument()
    expect(screen.getByText('4m ago')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sync now' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('inline: includes sync errors', async () => {
    serve('HTTP 401 Unauthorized')
    renderWith(<BrokerSyncBar />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Stocks ISA: last sync failed (HTTP 401 Unauthorized)')
  })
})

describe('SyncErrors', () => {
  it('shows only accounts whose last sync failed', async () => {
    serve('HTTP 401 Unauthorized')
    renderWith(<SyncErrors />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Stocks ISA: last sync failed (HTTP 401 Unauthorized)')
    expect(screen.queryByRole('button', { name: 'Sync now' })).not.toBeInTheDocument()
  })

  it('renders nothing when every sync worked', async () => {
    serve(null)
    const { container } = render(
      <QueryClientProvider client={new QueryClient()}>
        <SyncErrors />
      </QueryClientProvider>,
    )
    await vi.waitFor(() => expect(fetch).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })
})
