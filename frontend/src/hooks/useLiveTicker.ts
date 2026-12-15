import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { useFeed } from '../api/hooks'
import type { FeedItem } from '../api/types'
import { mergeTickerItems } from '../lib/ticker'

const TICKER_SIZE = 30
/** Batch feed refreshes when several items arrive together (e.g. the 07:00 RNS burst). */
const REFRESH_DELAY_MS = 2_000

/**
 * Latest relevant items for the ticker: the first feed page, then anything pushed over
 * /api/feed/stream. EventSource reconnects by itself if the connection drops.
 */
export function useLiveTicker() {
  const initial = useFeed({ limit: TICKER_SIZE })
  const client = useQueryClient()
  const [live, setLive] = useState<FeedItem[]>([])
  const [connected, setConnected] = useState(false)
  const refreshTimer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)

  useEffect(() => {
    const refreshSoon = () => {
      clearTimeout(refreshTimer.current)
      refreshTimer.current = setTimeout(() => client.invalidateQueries({ queryKey: ['feed'] }), REFRESH_DELAY_MS)
    }
    const source = new EventSource('/api/feed/stream')
    source.addEventListener('ready', () => setConnected(true))
    source.addEventListener('item', (event) => {
      const item = JSON.parse((event as MessageEvent<string>).data) as FeedItem
      setLive((current) => mergeTickerItems(current, [item], TICKER_SIZE))
      refreshSoon()
    })
    // Items now grouped under an earlier report drop out; the refresh brings the grouping and any AI notes.
    source.addEventListener('triaged', (event) => {
      const grouped = new Set(JSON.parse((event as MessageEvent<string>).data) as string[])
      setLive((current) => current.filter((item) => !grouped.has(item.key)))
      refreshSoon()
    })
    source.onerror = () => setConnected(false)
    return () => {
      clearTimeout(refreshTimer.current)
      source.close()
    }
  }, [client])

  const firstPage = initial.data?.pages[0]?.items ?? []
  return {
    items: mergeTickerItems(firstPage, live, TICKER_SIZE),
    connected,
    isLoading: initial.isPending,
  }
}
