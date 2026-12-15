import type { FeedItem } from '../api/types'

export function feedItem(key: string, publishedAt: string, overrides: Partial<FeedItem> = {}): FeedItem {
  return {
    key,
    kind: 'NEWS',
    id: Number(key.replace(/\D/g, '')) || 1,
    title: `Headline ${key}`,
    url: `https://example.com/${key}`,
    source: 'Test',
    summary: null,
    aiSummary: null,
    publishedAt,
    companies: [{ symbol: 'VOD.L', name: 'Vodafone', relevance: 0.9, aiRelevance: null }],
    filingType: null,
    category: null,
    noisy: false,
    kept: false,
    also: [],
    aiPending: false,
    ...overrides,
  }
}
