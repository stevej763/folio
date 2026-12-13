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
    vi.stubGlobal('fetch', vi.fn(async () => new Response(null, { status: 401 })))
    renderGate()
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument()
    expect(screen.queryByText('Dashboard content')).not.toBeInTheDocument()
  })

  it('shows the app when logged in or when login is switched off', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify({ authEnabled: false, username: null }), { status: 200 })),
    )
    renderGate()
    expect(await screen.findByText('Dashboard content')).toBeInTheDocument()
  })
})
