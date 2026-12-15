import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { afterEach, expect, it, vi } from 'vitest'
import { feedItem } from '../test/fixtures'
import { useLiveTicker } from './useLiveTicker'

afterEach(() => vi.unstubAllGlobals())

it('drops live items that turn out to repeat an earlier story', async () => {
  const listeners = new Map<string, (event: MessageEvent<string>) => void>()
  vi.stubGlobal(
    'EventSource',
    class {
      addEventListener(name: string, listener: (event: MessageEvent<string>) => void) {
        listeners.set(name, listener)
      }
      close() {}
    },
  )
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(JSON.stringify({ items: [], nextCursor: null }))),
  )
  const send = (name: string, data: unknown) =>
    act(() => listeners.get(name)!(new MessageEvent(name, { data: JSON.stringify(data) })))
  const client = new QueryClient()
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  )
  const { result } = renderHook(() => useLiveTicker(), { wrapper })
  await waitFor(() => expect(result.current.isLoading).toBe(false))

  send('item', feedItem('news-2', new Date().toISOString()))
  expect(result.current.items.map((i) => i.key)).toEqual(['news-2'])
  send('triaged', ['news-2'])
  expect(result.current.items).toEqual([])
})
