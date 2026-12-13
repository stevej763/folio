import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { feedItem } from '../test/fixtures'
import { FeedList } from './FeedList'

afterEach(() => vi.unstubAllGlobals())

describe('FeedList actions', () => {
  it('keeps an article and blocks its publisher', async () => {
    const item = feedItem('news-42', new Date().toISOString(), { id: 42, source: 'Wisevoter', title: 'Vodafone stake rises' })
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
      if ((init?.method ?? 'GET') === 'GET') return new Response(JSON.stringify({ items: [item], nextCursor: null }))
      return new Response(null, { status: url.includes('blocked') ? 201 : 204 })
    })
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('confirm', () => true)

    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter>
          <FeedList />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    fireEvent.click(await screen.findByRole('button', { name: 'Keep' }))
    fireEvent.click(screen.getByRole('button', { name: 'Block Wisevoter' }))

    await vi.waitFor(() => {
      const calls = fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url}`)
      expect(calls).toContain('PUT /api/articles/42/keep')
      expect(calls).toContain('POST /api/admin/blocked-publishers')
    })
  })
})
