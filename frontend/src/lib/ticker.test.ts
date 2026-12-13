import { describe, expect, it } from 'vitest'
import { feedItem } from '../test/fixtures'
import { mergeTickerItems } from './ticker'

describe('mergeTickerItems', () => {
  it('puts the newest first and drops duplicates', () => {
    const current = [feedItem('news-1', '2026-12-13T09:00:00Z'), feedItem('news-2', '2026-12-13T08:00:00Z')]
    const incoming = [feedItem('filing-7', '2026-12-13T09:30:00Z'), feedItem('news-1', '2026-12-13T09:00:00Z')]

    expect(mergeTickerItems(current, incoming).map((i) => i.key)).toEqual(['filing-7', 'news-1', 'news-2'])
  })

  it('caps the list', () => {
    const many = Array.from({ length: 40 }, (_, i) =>
      feedItem(`news-${i}`, new Date(Date.UTC(2026, 11, 13, 0, i)).toISOString()),
    )
    const merged = mergeTickerItems([], many, 30)
    expect(merged).toHaveLength(30)
    expect(merged[0].key).toBe('news-39')
  })
})
