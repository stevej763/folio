import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthGate } from './AuthGate'
import { UserMenu } from './UserMenu'

/**
 * A fake server: tracks whether there is a session and whether the permanent password has been set,
 * and answers /api/auth/* like the backend does, including CSRF: every response (re)issues the
 * XSRF-TOKEN cookie, sign-out deletes it, and POSTs without the matching header are refused (403).
 */
function fakeServer() {
  const state = { signedIn: false, passwordSet: false }
  const TOKEN = 'csrf-123'
  const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const headers = new Headers(init?.headers)
    if (method === 'POST' && headers.get('X-XSRF-TOKEN') !== TOKEN) {
      return new Response(null, { status: 403 })
    }
    if (url === '/api/auth/logout' && method === 'POST') {
      state.signedIn = false
      document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
      return new Response(null, { status: 204 })
    }
    document.cookie = `XSRF-TOKEN=${TOKEN}; path=/`
    if (url === '/api/auth/me') {
      return state.signedIn
        ? new Response(JSON.stringify({ username: 'stevej', passwordChangeRequired: !state.passwordSet }), {
            status: 200,
          })
        : new Response(null, { status: 401 })
    }
    if (url === '/api/auth/login' && method === 'POST') {
      const body = new URLSearchParams(String(init?.body))
      const ok = body.get('username') === 'stevej' && body.get('password') === 'first-login-key'
      if (ok) state.signedIn = true
      return new Response(null, { status: ok ? 204 : 401 })
    }
    if (url === '/api/auth/password' && method === 'POST') {
      state.passwordSet = true
      return new Response(JSON.stringify({ username: 'stevej', passwordChangeRequired: false }), { status: 200 })
    }
    return new Response('[]', { status: 200 })
  })
  vi.stubGlobal('fetch', fetchMock)
  return state
}

function renderApp() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <AuthGate>
          <UserMenu />
          <p>Dashboard content</p>
        </AuthGate>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

async function signIn(username: string, password: string) {
  fireEvent.change(await screen.findByLabelText('Username'), { target: { value: username } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: password } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

afterEach(() => vi.unstubAllGlobals())

describe('first sign-in flow', () => {
  it('goes from the .env credentials to setting the permanent password, then into the app', async () => {
    fakeServer()
    renderApp()

    await signIn('stevej', 'first-login-key')
    expect(await screen.findByRole('heading', { name: 'Choose your password' })).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Default password'), { target: { value: 'first-login-key' } })
    fireEvent.change(screen.getByLabelText(/^New password/), { target: { value: 'my-permanent-password' } })
    fireEvent.change(screen.getByLabelText('Repeat new password'), { target: { value: 'my-permanent-password' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save password' }))

    expect(await screen.findByText('Dashboard content')).toBeInTheDocument()
  })

  it('shows an error for wrong credentials and stays on the login page', async () => {
    fakeServer()
    renderApp()
    await signIn('stevej', 'nope')
    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong username or password')
  })

  it('signing out returns to the login page, and signing straight back in works', async () => {
    const state = fakeServer()
    state.signedIn = true
    state.passwordSet = true
    renderApp()
    fireEvent.click(await screen.findByRole('button', { name: 'Account menu' }))
    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }))
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument()

    // Sign-out deleted the CSRF cookie; signing in again must still be accepted.
    await signIn('stevej', 'first-login-key')
    expect(await screen.findByText('Dashboard content')).toBeInTheDocument()
  })

  it('signs in even when the page has no CSRF cookie yet', async () => {
    fakeServer()
    renderApp()
    await screen.findByLabelText('Username')
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
    await signIn('stevej', 'first-login-key')
    expect(await screen.findByRole('heading', { name: 'Choose your password' })).toBeInTheDocument()
  })
})
