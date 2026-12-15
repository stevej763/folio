import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { EmailPreview, EmailSettings } from '../api/types'
import { DailyEmailSettingsForm } from './DailyEmailSettingsForm'

const base: EmailSettings = {
  enabled: true,
  recipient: 'me@example.com',
  sendTime: '07:30',
  mailConfigured: true,
  from: 'folio@example.com',
  lastSentOn: '2026-12-14',
  lastAttemptAt: null,
  lastError: null,
  roundups: [
    { kind: 'WEEKLY', enabled: false, lastSentOn: null, lastAttemptAt: null, lastError: null },
    { kind: 'MONTHLY', enabled: true, lastSentOn: '2026-12-01', lastAttemptAt: null, lastError: null },
    { kind: 'YEARLY', enabled: false, lastSentOn: null, lastAttemptAt: null, lastError: null },
  ],
  whatHappened: false,
  aiAvailable: true,
}

const preview: EmailPreview = {
  subject: 'Daily Portfolio Update for Friday 11 Dec',
  from: 'folio@example.com',
  to: 'me@example.com',
  html: '<html><body>Hi Me, here’s your daily portfolio update</body></html>',
  text: 'Hi Me',
}

function serve(settings: EmailSettings, onSend?: (init: RequestInit | undefined, url: string) => Response) {
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.includes('/preview')) return new Response(JSON.stringify(preview))
    if (!init?.method || init.method === 'GET') return new Response(JSON.stringify(settings))
    return onSend?.(init, url) ?? new Response(null, { status: 204 })
  })
  vi.stubGlobal('fetch', fetch)
  return fetch
}

function renderForm() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <DailyEmailSettingsForm />
    </QueryClientProvider>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('DailyEmailSettingsForm', () => {
  it('shows the saved settings and when it last went out', async () => {
    serve(base)
    renderForm()

    expect(await screen.findByLabelText('Send to')).toHaveValue('me@example.com')
    expect(screen.getByLabelText('At (London time)')).toHaveValue('07:30')
    expect(screen.getByLabelText('Daily update')).toBeChecked()
    expect(screen.getByText(/Last sent Mon 14 Dec\./)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Send test email' })).toBeEnabled()
  })

  it('without SMTP: says how to set it up and disables everything', async () => {
    serve({ ...base, mailConfigured: false, recipient: null, enabled: false, lastSentOn: null })
    renderForm()

    expect(await screen.findByRole('note')).toHaveTextContent('Email isn’t set up')
    expect(screen.getByLabelText('Send to')).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Send test email' })).toBeDisabled()
  })

  it('saves changes, and the test send waits until they are saved', async () => {
    const fetch = serve(base, (init) => {
      const { roundups, ...rest } = JSON.parse(init!.body as string)
      const saved = base.roundups.map((r) => ({ ...r, enabled: roundups[r.kind] }))
      return new Response(JSON.stringify({ ...base, ...rest, roundups: saved }))
    })
    renderForm()

    fireEvent.change(await screen.findByLabelText('At (London time)'), { target: { value: '06:45' } })
    expect(screen.getByRole('button', { name: 'Send test email' })).toBeDisabled()

    fireEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Saved.')
    const put = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(JSON.parse(put![1]!.body as string)).toEqual({
      enabled: true,
      recipient: 'me@example.com',
      sendTime: '06:45',
      roundups: { WEEKLY: false, MONTHLY: true, YEARLY: false },
      whatHappened: false,
    })
    await waitFor(() => expect(screen.getByRole('button', { name: 'Send test email' })).toBeEnabled())
  })

  it('switches the AI paragraph on, when there is a Claude key', async () => {
    const fetch = serve(base, () => new Response(JSON.stringify({ ...base, whatHappened: true })))
    renderForm()

    fireEvent.click(await screen.findByLabelText('Add an AI “What happened” paragraph'))
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Saved.')
    const put = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(JSON.parse(put![1]!.body as string)).toMatchObject({ whatHappened: true })
    expect(screen.getByLabelText('Add an AI “What happened” paragraph')).toBeChecked()
  })

  it('cannot switch the AI paragraph on without a Claude key', async () => {
    serve({ ...base, aiAvailable: false })
    renderForm()

    expect(await screen.findByLabelText('Add an AI “What happened” paragraph')).toBeDisabled()
    expect(screen.getByText('ANTHROPIC_API_KEY')).toBeInTheDocument()
  })

  it('shows why a test send failed, and the last scheduled failure', async () => {
    serve(
      { ...base, lastError: '535 Authentication failed' },
      () => new Response(JSON.stringify({ detail: "Couldn't send: 535 Authentication failed" }), { status: 502 }),
    )
    renderForm()

    expect(await screen.findByText('The last send failed: 535 Authentication failed')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Send test email' }))
    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't send: 535 Authentication failed")
  })

  it('switches a round-up on, and previews or tests whichever email is picked', async () => {
    const fetch = serve(base)
    renderForm()

    expect(await screen.findByLabelText('Monthly round-up')).toBeChecked()
    fireEvent.click(screen.getByLabelText('Weekly round-up'))
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
    fireEvent.click(screen.getByLabelText('Weekly round-up'))
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()

    fireEvent.change(screen.getByLabelText('Which email'), { target: { value: 'YEARLY' } })
    fireEvent.click(screen.getByRole('button', { name: 'Preview' }))
    await screen.findByRole('region', { name: 'Email preview' })
    expect(fetch.mock.calls.some(([url]) => url.endsWith('/preview?kind=yearly'))).toBe(true)

    fireEvent.click(screen.getByRole('button', { name: 'Send test email' }))
    expect(await screen.findByRole('status')).toHaveTextContent('Test end of year review sent to me@example.com.')
    const post = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(post![0]).toContain('/test?kind=yearly')
  })

  it('shows a failed round-up', async () => {
    serve({ ...base, roundups: [{ ...base.roundups[0], enabled: true, lastError: '421 Try later' }] })
    renderForm()

    expect(await screen.findByText('The last weekly round-up failed: 421 Try later')).toBeInTheDocument()
  })

  it('previews today’s email without sending it, even before SMTP is set up', async () => {
    const fetch = serve({ ...base, mailConfigured: false })
    renderForm()

    fireEvent.click(await screen.findByRole('button', { name: 'Preview' }))

    const panel = await screen.findByRole('region', { name: 'Email preview' })
    expect(panel).toHaveTextContent('SubjectDaily Portfolio Update for Friday 11 Dec')
    expect(panel).toHaveTextContent('FromFolio <folio@example.com>')
    expect(screen.getByTitle('Email preview')).toHaveAttribute('srcdoc', preview.html)
    expect(screen.getByTitle('Email preview')).toHaveAttribute('sandbox', '')
    expect(fetch.mock.calls.every(([, init]) => !init?.method || init.method === 'GET')).toBe(true)

    fireEvent.click(screen.getByRole('button', { name: 'Close preview' }))
    await waitFor(() => expect(screen.queryByRole('region', { name: 'Email preview' })).not.toBeInTheDocument())
  })
})
