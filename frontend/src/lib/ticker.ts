import type { FeedItem } from '../api/types'

/**
 * Adds live items to the ticker: newest first, no duplicates (an item can arrive both in the initial
 * page and over the stream), capped so the ticker stays readable.
 */
export function mergeTickerItems(current: FeedItem[], incoming: FeedItem[], max = 30): FeedItem[] {
  const byKey = new Map<string, FeedItem>()
  for (const item of [...incoming, ...current]) {
    if (!byKey.has(item.key)) byKey.set(item.key, item)
  }
  return [...byKey.values()]
    .sort((a, b) => new Date(b.publishedAt).getTime() - new Date(a.publishedAt).getTime())
    .slice(0, max)
}
