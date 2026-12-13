import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Portfolio } from '../api/types'
import { HoldingsTable } from './HoldingsTable'
import { PortfolioSummary } from './PortfolioSummary'

const portfolio: Portfolio = {
  holdings: [
    {
      symbol: 'VOD.L', name: 'Vodafone', shares: 1000, price: 115.5, priceCurrency: 'GBX', dayChangePercent: 3.68,
      currency: 'GBP', value: 1155, cost: 984, gain: 171, gainPercent: 17.38, valueGbp: 1155, costGbp: 984, gainGbp: 171,
    },
    {
      symbol: 'AAPL', name: 'Apple', shares: 5, price: 338.65, priceCurrency: 'USD', dayChangePercent: -0.81,
      currency: 'USD', value: 1693.25, cost: 900, gain: 793.25, gainPercent: 88.14, valueGbp: 1306.82, costGbp: 694.61,
      gainGbp: 612.22,
    },
  ],
  totals: { valueGbp: 2461.82, costGbp: 1678.61, gainGbp: 783.21, gainPercent: 46.66, complete: true },
  fxDate: '2026-12-11',
}

afterEach(() => {
  vi.unstubAllGlobals()
  sessionStorage.clear()
})

describe('HoldingsTable', () => {
  it('shows skeleton placeholders while the portfolio is loading', () => {
    vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>(() => {})))
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <PortfolioSummary />
          <HoldingsTable />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(screen.getByRole('status')).toHaveTextContent('Loading holdings…')
    expect(document.querySelector('.holdings-skeleton tbody')?.children).toHaveLength(3)
    expect(document.querySelectorAll('.summary-skeleton .skeleton')).toHaveLength(3)
  })

  it('shows pence prices, native values and pound totals', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(portfolio), { status: 200 })))
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <HoldingsTable />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('115.50p')).toBeInTheDocument()
    expect(screen.getByText('US$1,693.25')).toBeInTheDocument()
    expect(screen.getByText('£1,306.82')).toBeInTheDocument()
    expect(screen.getByText('£2,461.82')).toBeInTheDocument()
    expect(screen.getByText(/ECB exchange rates from 2026-12-11/)).toBeInTheDocument()
  })

  it('shows the last portfolio immediately while refreshing it in the background', async () => {
    const cached = { ...portfolio, holdings: [{ ...portfolio.holdings[0], name: 'Cached Vodafone' }] }
    sessionStorage.setItem('newstracker.portfolio.v1', JSON.stringify(cached))
    let resolveFetch: ((response: Response) => void) | undefined
    vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>((resolve) => { resolveFetch = resolve })))

    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <HoldingsTable />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(screen.getByText('Cached Vodafone')).toBeInTheDocument()
    expect(sessionStorage.getItem('folio.portfolio.v1')).toBe(JSON.stringify(cached))
    expect(sessionStorage.getItem('newstracker.portfolio.v1')).toBeNull()
    resolveFetch?.(new Response(JSON.stringify(portfolio), { status: 200 }))
    expect(await screen.findByText('Vodafone')).toBeInTheDocument()
  })
})
