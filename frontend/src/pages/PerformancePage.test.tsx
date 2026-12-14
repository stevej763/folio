import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import type { HistoryPoint } from '../api/types'
import { londonToday } from '../lib/history'
import { PROJECTION_KEY, setProjectionSettings } from '../hooks/useProjectionSettings'
import { PerformancePage } from './PerformancePage'

const today = londonToday()
const daysAgo = (n: number) => new Date(Date.parse(today) - n * 86_400_000).toISOString().slice(0, 10)

const history: HistoryPoint[] = [
  { date: daysAgo(10), value: 10_000, cash: 500, investedValue: 9_500, investedCost: 9_000, netContributed: 9_000 },
  { date: daysAgo(1), value: 10_800, cash: 500, investedValue: 10_300, investedCost: 9_500, netContributed: 9_500 },
]

const status = {
  configured: true,
  running: false,
  unmapped: [],
  accounts: [{ account: 'ISA', figures: { currency: 'GBP', totalValue: 10_800 } }],
}

function serve(routes: Record<string, unknown>) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => {
      const path = url.split('?')[0]
      return new Response(JSON.stringify(routes[path] ?? null), { status: 200 })
    }),
  )
}

function renderPage() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <PerformancePage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeAll(() => {
  // Recharts measures its container; jsdom has no layout.
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  )
})

afterEach(() => {
  vi.unstubAllGlobals()
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe() {}
      unobserve() {}
      disconnect() {}
    },
  )
  localStorage.clear()
  setProjectionSettings(null)
})

describe('PerformancePage', () => {
  it('shows the change over the range and the growth excluding deposits', async () => {
    serve({
      '/api/portfolio/history': history,
      '/api/trading212/status': status,
      '/api/portfolio/contributions': {
        netContributed: 9_500,
        averageMonthly: 400,
        firstDeposit: daysAgo(300),
        movements: [],
      },
      '/api/trading212/dividends/summary': [],
    })
    renderPage()

    expect(await screen.findByText('+£800.00')).toBeInTheDocument()
    // £800 rise, £500 of it paid in.
    expect(screen.getByText('+£300.00')).toBeInTheDocument()
    // The projection starts from today's value with the average monthly deposit filled in.
    expect(await screen.findByLabelText('Paid in each month (£)')).toHaveValue(400)
    expect(screen.getByText(/Scenarios: 4%, 7% and 10% a year/)).toBeInTheDocument()
  })

  it('warns when contributions go over the ISA allowance', async () => {
    serve({
      '/api/portfolio/history': history,
      '/api/trading212/status': status,
      '/api/portfolio/contributions': { netContributed: 0, averageMonthly: null, firstDeposit: null, movements: [] },
      '/api/trading212/dividends/summary': [],
    })
    renderPage()

    const monthly = await screen.findByLabelText('Paid in each month (£)')
    fireEvent.change(monthly, { target: { value: '2000' } })
    expect(screen.getByText(/over the £20,000 ISA allowance/)).toBeInTheDocument()
  })

  it('keeps the years and monthly amount in this browser, and lets the field be cleared while typing', async () => {
    serve({
      '/api/portfolio/history': history,
      '/api/trading212/status': status,
      '/api/portfolio/contributions': { netContributed: 0, averageMonthly: 375, firstDeposit: null, movements: [] },
      '/api/trading212/dividends/summary': [],
    })
    renderPage()

    const monthly = await screen.findByLabelText('Paid in each month (£)')
    expect(monthly).toHaveValue(375)
    fireEvent.change(monthly, { target: { value: '' } })
    expect(monthly).toHaveValue(null)
    fireEvent.change(monthly, { target: { value: '500' } })
    fireEvent.blur(monthly)
    expect(monthly).toHaveValue(500)

    fireEvent.change(screen.getByLabelText('Years'), { target: { value: '30' } })
    expect(JSON.parse(localStorage.getItem(PROJECTION_KEY)!)).toMatchObject({ monthly: 500, years: 30 })

    fireEvent.click(screen.getByRole('button', { name: /Use my 12-month average/ }))
    expect(monthly).toHaveValue(375)
  })

  it('uses Monte Carlo when chosen in settings', async () => {
    setProjectionSettings({ mode: 'montecarlo', runs: 200 })
    serve({
      '/api/portfolio/history': history,
      '/api/trading212/status': status,
      '/api/portfolio/contributions': { netContributed: 0, averageMonthly: 100, firstDeposit: null, movements: [] },
      '/api/trading212/dividends/summary': [],
    })
    renderPage()

    expect(await screen.findByText(/Monte Carlo: 7% a year on average, 15% volatility, 200 runs/)).toBeInTheDocument()
    expect(await screen.findByText(/Median in 20 years/)).toBeInTheDocument()
    setProjectionSettings(null)
  })

  it('offers a snapshot when there is no history yet', async () => {
    serve({
      '/api/portfolio/history': [],
      '/api/trading212/status': status,
      '/api/portfolio/contributions': { netContributed: 0, averageMonthly: null, firstDeposit: null, movements: [] },
      '/api/trading212/dividends/summary': [],
    })
    renderPage()

    expect(await screen.findByRole('button', { name: 'Take a snapshot now' })).toBeInTheDocument()
  })
})
