import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { UserMenu } from './UserMenu'

beforeEach(() => {
  vi.stubGlobal(
    'fetch',
    vi.fn(
      async () => new Response(JSON.stringify({ username: 'steve', passwordChangeRequired: false }), { status: 200 }),
    ),
  )
})

afterEach(() => vi.unstubAllGlobals())

function renderMenu() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <UserMenu />
        <p>Outside</p>
        <Routes>
          <Route path="/" element={<p>Home page</p>} />
          <Route path="/settings" element={<p>Settings page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('UserMenu', () => {
  it('shows the initial and name, and opens a menu with Settings and Sign out', async () => {
    renderMenu()
    const button = await screen.findByRole('button', { name: 'Account menu' })
    expect(button).toHaveTextContent('Ssteve')
    expect(button).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument()

    fireEvent.click(button)
    expect(button).toHaveAttribute('aria-expanded', 'true')
    const menu = document.getElementById(button.getAttribute('aria-controls')!)
    expect(menu).toContainElement(screen.getByRole('link', { name: 'Settings' }))
    expect(menu).toContainElement(screen.getByRole('button', { name: 'Sign out' }))
  })

  it('closes on Escape and returns focus to the button', async () => {
    renderMenu()
    const button = await screen.findByRole('button', { name: 'Account menu' })
    fireEvent.click(button)
    screen.getByRole('link', { name: 'Settings' }).focus()

    fireEvent.keyDown(document, { key: 'Escape' })
    expect(screen.queryByRole('link', { name: 'Settings' })).not.toBeInTheDocument()
    expect(button).toHaveFocus()
  })

  it('closes on a click outside it', async () => {
    renderMenu()
    fireEvent.click(await screen.findByRole('button', { name: 'Account menu' }))
    fireEvent.pointerDown(screen.getByText('Outside'))
    expect(screen.queryByRole('link', { name: 'Settings' })).not.toBeInTheDocument()
  })

  it('closes when the route changes', async () => {
    renderMenu()
    fireEvent.click(await screen.findByRole('button', { name: 'Account menu' }))
    fireEvent.click(screen.getByRole('link', { name: 'Settings' }))
    expect(await screen.findByText('Settings page')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Settings' })).not.toBeInTheDocument()
  })
})
