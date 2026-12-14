import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { BrokerDividend, DividendSummary } from '../api/types'
import { DividendsPage } from './DividendsPage'

const summary: DividendSummary[] = [
  {
    currency: 'GBP',
    total: 250.5,
    last12Months: 180.25,
    byYear: [
      { year: 2026, amount: 180.25, payments: 3 },
      { year: 2025, amount: 70.25, payments: 1 },
    ],
    byCompany: [
      {
        symbol: 'VOD.L',
        name: 'Vodafone',
        ticker: 'VODl_EQ',
        amount: 200,
        payments: 3,
        lastPaidOn: '2026-08-01T08:00:00Z',
      },
      { symbol: null, name: 'SAP', ticker: 'SAPd_EQ', amount: 50.5, payments: 1, lastPaidOn: '2025-05-20T08:00:00Z' },
    ],
  },
]
const payments: BrokerDividend[] = [
  {
    account: 'ISA',
    symbol: 'VOD.L',
    name: 'Vodafone',
    ticker: 'VODl_EQ',
    amount: 94.5,
    currency: 'GBP',
    grossPerShare: 2.25,
    tickerCurrency: 'GBX',
    quantity: 4200,
    paidOn: '2026-08-01T08:00:00Z',
  },
]

afterEach(() => vi.unstubAllGlobals())

describe('DividendsPage', () => {
  it('shows totals, years, companies (linking supported ones) and payments', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        const body =
          url === '/api/trading212/dividends/summary'
            ? summary
            : url === '/api/trading212/dividends'
              ? payments
              : { configured: true, running: false, accounts: [], unmapped: [] }
        return new Response(JSON.stringify(body), { status: 200 })
      }),
    )
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <DividendsPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('£250.50')).toBeInTheDocument()
    expect(screen.getByText('£180.25', { selector: 'dd' })).toBeInTheDocument()
    const companies = screen.getByRole('heading', { name: 'By company' }).parentElement!
    expect(within(companies).getByRole('link', { name: 'VOD.L' })).toHaveAttribute('href', '/company/VOD.L')
    expect(within(companies).getByText('SAPd_EQ')).toBeInTheDocument()
    const paymentsPanel = screen.getByRole('heading', { name: 'Payments' }).parentElement!
    expect(await within(paymentsPanel).findByText('£94.50')).toBeInTheDocument()
    expect(within(paymentsPanel).getByText('2.25p')).toBeInTheDocument()
  })
})
