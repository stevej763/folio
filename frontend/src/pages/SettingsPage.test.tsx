import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { AiSettings, BlockedPublisher, EmailSettings, SummaryStatus, TriageStatus } from '../api/types'
import { AccountRedirect, SettingsPage } from './SettingsPage'

const email: EmailSettings = {
  enabled: true,
  recipient: 'me@example.com',
  sendTime: '07:30',
  mailConfigured: true,
  from: 'folio@example.com',
  lastSentOn: '2026-12-11',
  lastAttemptAt: null,
  lastError: 'nope',
  roundups: [],
  whatHappened: false,
  aiAvailable: true,
}
const ai: AiSettings = { filingSummaries: true, newsTriage: true, available: true }
const today = { filingCap: 200, tokenCap: 1000, inputTokens: 0, outputTokens: 0, estimatedCostUsd: 0 }
const summaries = { enabled: true, configured: true, lastError: null, pausedUntil: null, today } as SummaryStatus
const triage = { enabled: true, configured: true, lastError: null, pausedUntil: null, today } as unknown as TriageStatus
const blocked: BlockedPublisher[] = [{ id: 1, name: 'StockInvest.us', blockedAt: '2026-12-01T00:00:00Z' }]

function stubServer(overrides: Record<string, unknown> = {}) {
  const routes: Record<string, unknown> = {
    '/api/auth/me': { username: 'steve', passwordChangeRequired: false },
    '/api/settings/email': email,
    '/api/settings/ai': ai,
    '/api/admin/summaries': summaries,
    '/api/admin/triage': triage,
    '/api/admin/blocked-publishers': blocked,
    '/api/trading212/status': { configured: true, running: false, unmapped: [], accounts: [{ account: 'ISA' }] },
    ...overrides,
  }
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    if (init?.method === 'DELETE') return new Response(null, { status: 204 })
    if (init?.method === 'POST')
      return new Response(JSON.stringify({ id: 2, name: 'x', blockedAt: '' }), { status: 201 })
    return url in routes ? new Response(JSON.stringify(routes[url])) : new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderSettings(path = '/settings') {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="/account" element={<AccountRedirect />} />
        </Routes>
        <Where />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

function Where() {
  const { pathname, hash } = useLocation()
  return <output aria-label="location">{pathname + hash}</output>
}

afterEach(() => vi.unstubAllGlobals())

describe('SettingsPage', () => {
  it('has the five sections, each linked from the section nav', async () => {
    stubServer()
    renderSettings()

    const nav = screen.getByRole('navigation', { name: 'Settings sections' })
    expect(
      within(nav)
        .getAllByRole('link')
        .map((a) => a.textContent),
    ).toEqual(['General', 'Portfolio', 'Emails', 'News & filings', 'Account'])
    expect(within(nav).getByRole('link', { name: 'General' })).toHaveAttribute('aria-current', 'true')
    for (const name of ['General', 'Portfolio', 'Emails', 'News & filings', 'Account']) {
      expect(screen.getByRole('region', { name })).toBeInTheDocument()
    }
    expect(screen.getByRole('link', { name: 'Status' })).toHaveAttribute('href', '/status')
  })

  it('shows each section’s health as a chip linking to its card on Status', async () => {
    stubServer({ '/api/admin/summaries': { ...summaries, pausedUntil: '2026-12-14T09:30:00Z' } })
    renderSettings()

    const emails = await screen.findByRole('link', { name: '1 failing · Status ›' })
    expect(emails).toHaveAttribute('href', '/status#emails')
    const news = await screen.findByRole('link', { name: 'Summaries paused · Status ›' })
    expect(news).toHaveAttribute('href', '/status#ai')
    // The nav flags the section that has a problem.
    expect(within(screen.getByRole('navigation')).getByRole('img', { name: 'Summaries paused' })).toBeInTheDocument()
  })

  it('shows no delivery result, only the chip, for the emails', async () => {
    stubServer()
    renderSettings()

    await screen.findByRole('link', { name: '1 failing · Status ›' })
    expect(screen.queryByText(/The last send failed/)).not.toBeInTheDocument()
  })

  it('lists the blocked publishers and blocks and unblocks them', async () => {
    const fetchMock = stubServer()
    renderSettings()

    const list = await screen.findByRole('list', { name: 'Blocked publishers' })
    expect(await within(list).findByText('StockInvest.us')).toBeInTheDocument()

    fireEvent.click(await screen.findByRole('button', { name: 'Unblock StockInvest.us' }))
    fireEvent.change(screen.getByLabelText('Publisher to block'), { target: { value: 'Traders Union' } })
    fireEvent.click(screen.getByRole('button', { name: 'Block' }))

    await vi.waitFor(() => {
      const calls = fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url} ${init?.body ?? ''}`)
      expect(calls).toContain('DELETE /api/admin/blocked-publishers/1 ')
      expect(calls).toContain('POST /api/admin/blocked-publishers {"name":"Traders Union"}')
    })
  })

  it('shows who is signed in, with Sign out, and the password form', async () => {
    stubServer()
    renderSettings()

    const account = screen.getByRole('region', { name: 'Account' })
    expect(await within(account).findByText('steve')).toBeInTheDocument()
    expect(await within(account).findByText('Trading 212: Stocks ISA')).toBeInTheDocument()
    expect(within(account).getByRole('button', { name: 'Sign out' })).toBeInTheDocument()
    expect(within(account).getByLabelText('Current password')).toBeInTheDocument()
  })
})

describe('/account', () => {
  it('redirects to /settings, keeping the hash', async () => {
    stubServer()
    renderSettings('/account#email')

    expect(await screen.findByRole('navigation', { name: 'Settings sections' })).toBeInTheDocument()
    expect(screen.getByLabelText('location')).toHaveTextContent('/settings#email')
  })
})
