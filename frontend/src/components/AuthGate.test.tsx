import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthGate } from './AuthGate'

function renderGate() {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <AuthGate>
        <p>Dashboard content</p>
      </AuthGate>
    </QueryClientProvider>,
  )
}

afterEach(() => vi.unstubAllGlobals())

describe('AuthGate', () => {
  it('shows the login page when there is no session', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(null, { status: 401 })),
    )
    renderGate()
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument()
    expect(screen.queryByText('Dashboard content')).not.toBeInTheDocument()
  })

  it('shows the app when logged in', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () => new Response(JSON.stringify({ username: 'me', passwordChangeRequired: false }), { status: 200 }),
      ),
    )
    renderGate()
    expect(await screen.findByText('Dashboard content')).toBeInTheDocument()
  })

  it('makes a first-time user choose a password before showing the app', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () => new Response(JSON.stringify({ username: 'admin', passwordChangeRequired: true }), { status: 200 }),
      ),
    )
    renderGate()
    expect(await screen.findByRole('heading', { name: 'Choose your password' })).toBeInTheDocument()
    expect(screen.getByLabelText('Default password')).toBeInTheDocument()
    expect(screen.queryByText('Dashboard content')).not.toBeInTheDocument()
  })
})
