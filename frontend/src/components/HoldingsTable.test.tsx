import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Portfolio } from '../api/types'
import { HoldingsTable } from './HoldingsTable'
import { PortfolioSummary } from './PortfolioSummary'

const portfolio: Portfolio = {
  holdings: [
    {
      symbol: 'VOD.L', name: 'Vodafone', market: 'UK', assetType: 'STOCK', shares: 1000, price: 115.5, priceCurrency: 'GBX', dayChangePercent: 3.68,
      currency: 'GBP', value: 1155, cost: 984, gain: 171, gainPercent: 17.38, valueGbp: 1155, costGbp: 984, gainGbp: 171,
    },
    {
      symbol: 'AAPL', name: 'Apple', market: 'US', assetType: null, shares: 5, price: 338.65, priceCurrency: 'USD', dayChangePercent: -0.81,
      currency: 'USD', value: 1693.25, cost: 900, gain: 793.25, gainPercent: 88.14, valueGbp: 1306.82, costGbp: 694.61,
      gainGbp: 612.22,
    },
  ],
  totals: { valueGbp: 2461.82, costGbp: 1678.61, gainGbp: 783.21, gainPercent: 46.66, complete: true },
  fxDate: '2026-12-11',
  pricesPending: false,
}

afterEach(() => {
  vi.unstubAllGlobals()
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

  it('has no group headings when every holding is the same kind', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(portfolio), { status: 200 })))
    renderTable()

    expect(await screen.findByText('115.50p')).toBeInTheDocument()
    expect(screen.queryByText('Stocks', { selector: 'th' })).not.toBeInTheDocument()
    expect(screen.queryByText(/subtotal/)).not.toBeInTheDocument()
  })

  it('groups stocks apart from ETFs and funds, each with a subtotal', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(withFunds), { status: 200 })))
    renderTable()

    const [stocks, funds] = (await screen.findAllByRole('rowgroup')).filter((g) => g.classList.contains('holding-group'))
    expect(stocks.querySelector('.group-row th')).toHaveTextContent('Stocks 2')
    expect(stocks.querySelector('.subtotal-row th')).toHaveTextContent('Stocks subtotal')
    expect(within(stocks).getByText('VOD.L')).toBeInTheDocument()
    expect(within(stocks).getByText('£2,461.82')).toBeInTheDocument()
    expect(funds.querySelector('.group-row th')).toHaveTextContent('ETFs & funds 2')
    expect(within(funds).getByText('ISF.L')).toBeInTheDocument()
    expect(within(funds).getByText('SMT.L')).toBeInTheDocument()
    // 3,536.80 + 3,138.00
    expect(within(funds).getByText('£6,674.80')).toBeInTheDocument()
    expect(screen.getByText('£9,136.62')).toBeInTheDocument()
  })

  it('filters by type and search, totalling only what is shown', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(withFunds), { status: 200 })))
    renderTable()

    fireEvent.click(await screen.findByRole('radio', { name: 'ETFs & funds' }))
    expect(screen.queryByText('VOD.L')).not.toBeInTheDocument()
    expect(screen.getByText('ISF.L')).toBeInTheDocument()
    expect(screen.getByRole('rowheader', { name: 'Total shown' })).toBeInTheDocument()
    expect(screen.getByText(/Showing 2 of 4 holdings/)).toBeInTheDocument()

    fireEvent.change(screen.getByRole('searchbox', { name: 'Search holdings' }), { target: { value: 'scottish' } })
    expect(screen.queryByText('ISF.L')).not.toBeInTheDocument()
    expect(screen.getAllByText('£3,138.00').length).toBeGreaterThan(0)

    fireEvent.change(screen.getByRole('searchbox', { name: 'Search holdings' }), { target: { value: 'nothing' } })
    expect(screen.getByText(/No holdings match these filters/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }))
    expect(screen.getByText('VOD.L')).toBeInTheDocument()
    expect(screen.getByText('SMT.L')).toBeInTheDocument()
  })
})

const withFunds: Portfolio = {
  ...portfolio,
  holdings: [
    ...portfolio.holdings,
    {
      symbol: 'ISF.L', name: 'iShares Core FTSE 100', market: 'UK', assetType: 'ETF', shares: 400, price: 884.2,
      priceCurrency: 'GBX', dayChangePercent: 0.52, currency: 'GBP', value: 3536.8, cost: 3248, gain: 288.8,
      gainPercent: 8.89, valueGbp: 3536.8, costGbp: 3248, gainGbp: 288.8,
    },
    {
      symbol: 'SMT.L', name: 'Scottish Mortgage Investment Trust', market: 'UK', assetType: 'FUND', shares: 300,
      price: 1046, priceCurrency: 'GBX', dayChangePercent: -0.62, currency: 'GBP', value: 3138, cost: 2940, gain: 198,
      gainPercent: 6.73, valueGbp: 3138, costGbp: 2940, gainGbp: 198,
    },
  ],
  totals: { valueGbp: 9136.62, costGbp: 7866.61, gainGbp: 1270.01, gainPercent: 16.14, complete: true },
}

function renderTable() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <HoldingsTable />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}
