import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { Holding } from '../api/types'
import { groupHoldings, subtotal } from '../lib/holdings'
import { HoldingsList } from './HoldingsList'

const holdings: Holding[] = [
  {
    symbol: 'VOD.L',
    name: 'Vodafone Group Public Limited Company',
    market: 'UK',
    assetType: 'STOCK',
    shares: 4200,
    price: 74.36,
    priceCurrency: 'GBX',
    dayChangePercent: 3.68,
    currency: 'GBP',
    value: 3123.12,
    cost: 2990.4,
    gain: 132.72,
    gainPercent: 4.44,
    valueGbp: 3123.12,
    costGbp: 2990.4,
    gainGbp: 132.72,
  },
  {
    symbol: 'AAPL',
    name: 'Apple Inc.',
    market: 'US',
    assetType: 'STOCK',
    shares: 20,
    price: 335.5,
    priceCurrency: 'USD',
    dayChangePercent: -0.81,
    currency: 'USD',
    value: 6710,
    cost: 4600,
    gain: 2110,
    gainPercent: 45.87,
    valueGbp: 5178.27,
    costGbp: 3521.27,
    gainGbp: 1657,
  },
  {
    symbol: 'ISF.L',
    name: 'iShares Core FTSE 100 UCITS ETF',
    market: 'UK',
    assetType: 'ETF',
    shares: 300,
    price: 850,
    priceCurrency: 'GBX',
    dayChangePercent: 0.2,
    currency: 'GBP',
    value: 2550,
    cost: 2400,
    gain: 150,
    gainPercent: 6.25,
    valueGbp: 2550,
    costGbp: 2400,
    gainGbp: 150,
  },
]

function renderList() {
  const groups = groupHoldings(holdings)
  render(
    <MemoryRouter>
      <HoldingsList groups={groups} grouped total={subtotal(holdings)} totalLabel="Total" />
    </MemoryRouter>,
  )
}

describe('HoldingsList', () => {
  it('has a section per group, headed with its name, count and the column captions', () => {
    renderList()
    const stocks = screen.getByRole('region', { name: 'Stocks, 2' })
    expect(stocks.querySelector('.hl-head')).toHaveTextContent('Stocks · 2TodayValue / gain')
    expect(screen.getByRole('region', { name: 'ETFs & funds, 1' })).toBeInTheDocument()
  })

  it('links each holding to its company page, with its figures', () => {
    renderList()
    const vod = screen.getByRole('link', { name: /^VOD\.L/ })
    expect(vod).toHaveAttribute('href', '/company/VOD.L')
    expect(vod).toHaveTextContent('Vodafone Group Public Limited Company')
    expect(vod).toHaveTextContent('+3.68%')
    expect(vod).toHaveTextContent('£3,123.12')
    expect(vod).toHaveTextContent('+£132.72 · +4.4%')
  })

  it('adds the dollar value to US rows only, and shortens long gains', () => {
    renderList()
    const aapl = screen.getByRole('link', { name: /^AAPL/ })
    expect(aapl.querySelector('.hl-name')).toHaveTextContent('Apple Inc. · US$6,710.00')
    expect(aapl).toHaveTextContent('+£1,657 · +46%')
    expect(screen.getByRole('link', { name: /^VOD\.L/ }).querySelector('.hl-name')).not.toHaveTextContent('£')
  })

  it('ends each group with a subtotal and the list with the total', () => {
    renderList()
    const stocks = screen.getByRole('region', { name: 'Stocks, 2' })
    expect(within(stocks).getByText('Stocks subtotal').closest('p')).toHaveTextContent('£8,301.39')
    const total = document.querySelector('.hl-total')
    expect(total).toHaveTextContent('Total')
    expect(total).toHaveTextContent('£10,851.39')
    expect(total).toHaveTextContent('+£1,940 · +22%')
  })
})
