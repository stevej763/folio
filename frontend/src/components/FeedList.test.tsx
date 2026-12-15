import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { feedItem } from '../test/fixtures'
import { FeedList } from './FeedList'

afterEach(() => vi.unstubAllGlobals())

describe('FeedList actions', () => {
  it('keeps an article and blocks its publisher', async () => {
    const item = feedItem('news-42', new Date().toISOString(), {
      id: 42,
      source: 'Wisevoter',
      title: 'Vodafone stake rises',
    })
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

/** matchMedia that matches the given queries, e.g. a phone with a touch screen. */
function stubMedia(...matching: string[]) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: matching.includes(query),
    media: query,
    addEventListener: () => {},
    removeEventListener: () => {},
  }))
}

describe('FeedList on touch screens', () => {
  it('hides Keep and Block behind a ⋯ menu, and tags kept items', async () => {
    stubMedia('(hover: none)')
    const item = feedItem('news-42', new Date().toISOString(), {
      id: 42,
      source: 'Wisevoter',
      title: 'Vodafone stake rises',
    })
    const kept = feedItem('news-43', new Date().toISOString(), {
      id: 43,
      source: 'Reuters',
      title: 'Kept story',
      kept: true,
    })
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
      if ((init?.method ?? 'GET') === 'GET')
        return new Response(JSON.stringify({ items: [item, kept], nextCursor: null }))
      return new Response(null, { status: url.includes('blocked') ? 201 : 204 })
    })
    vi.stubGlobal('fetch', fetchMock)
    vi.stubGlobal('confirm', () => true)
    renderFeed()

    const more = await screen.findByRole('button', { name: 'Actions for Vodafone stake rises' })
    expect(screen.queryByRole('button', { name: 'Keep' })).not.toBeInTheDocument()
    expect(more).toHaveAttribute('aria-haspopup', 'menu')
    expect(screen.getByText('Kept').closest('.feed-item')).toHaveTextContent('Kept story')

    fireEvent.click(more)
    const menu = screen.getByRole('menu')
    expect(within(menu).getByRole('menuitem', { name: 'Keep' })).toHaveFocus()
    fireEvent.click(within(menu).getByRole('menuitem', { name: 'Keep' }))
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Actions for Kept story' }))
    expect(screen.getByRole('menuitem', { name: 'Unkeep' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('menuitem', { name: 'Block Reuters' }))

    await vi.waitFor(() => {
      const calls = fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url}`)
      expect(calls).toContain('PUT /api/articles/42/keep')
      expect(calls).toContain('POST /api/admin/blocked-publishers')
    })
  })
})

describe('FeedList on phones', () => {
  it('has Market, Companies and Filters in the row, and counts Type, options and search in the panel', async () => {
    stubMedia('(max-width: 720px)')
    serveFeed([])
    renderFeed()

    const filters = await screen.findByRole('button', { name: 'Filters' })
    expect(screen.getByRole('combobox', { name: 'Market' })).toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: 'Companies' })).toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: 'Type' })).not.toBeInTheDocument()
    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument()

    fireEvent.click(filters)
    fireEvent.change(screen.getByRole('combobox', { name: 'Type' }), { target: { value: 'NEWS' } })
    fireEvent.click(screen.getByLabelText('Kept only'))
    fireEvent.change(screen.getByRole('searchbox', { name: 'Search news' }), { target: { value: 'tower' } })
    expect(screen.getByRole('button', { name: 'Filters (3 on)' })).toBeInTheDocument()
  })

  it('on a company page, keeps Type in the row and opens search from its own button', async () => {
    stubMedia('(max-width: 720px)')
    serveFeed([])
    renderFeed({ base: { symbol: 'VOD.L' }, showStatusFilter: false })

    expect(await screen.findByRole('combobox', { name: 'Type' })).toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: 'Market' })).not.toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Search news' }))
    expect(screen.getByRole('searchbox', { name: 'Search news' })).toHaveFocus()
  })
})

function serveFeed(items: ReturnType<typeof feedItem>[]) {
  const fetchMock = vi.fn(async (url: string) => {
    void url
    return new Response(JSON.stringify({ items, nextCursor: null }))
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderFeed(props: Parameters<typeof FeedList>[0] = {}) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <FeedList {...props} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('FeedList toolbar', () => {
  it('has one row: Market, Companies, Type, Filters and search, with the options in a popover', async () => {
    serveFeed([])
    renderFeed()

    const toolbar = document.querySelector('.feed-filters') as HTMLElement
    expect(
      within(toolbar)
        .getAllByRole('combobox')
        .map((s) => s.getAttribute('aria-label')),
    ).toEqual(['Market', 'Companies', 'Type'])
    expect(within(toolbar).getByRole('searchbox', { name: 'Search news' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Kept only')).not.toBeInTheDocument()

    const button = screen.getByRole('button', { name: 'Filters' })
    expect(button).toHaveAttribute('aria-expanded', 'false')
    fireEvent.click(button)
    expect(button).toHaveAttribute('aria-expanded', 'true')
    const popover = document.getElementById(button.getAttribute('aria-controls')!)!
    expect(
      within(popover)
        .getAllByRole('checkbox')
        .map((c) => c.closest('label')!.textContent!.trim()),
    ).toEqual(['Show routine filings', 'Show off-topic news', 'Weaker matches', 'Kept only'])
    expect(within(popover).getByLabelText('Kept only').closest('label')).toHaveAttribute(
      'title',
      expect.stringMatching(/never removed/),
    )
  })

  it('counts the options that are on, and asks the server for them', async () => {
    const fetchMock = serveFeed([])
    renderFeed()

    fireEvent.click(screen.getByRole('button', { name: 'Filters' }))
    fireEvent.click(screen.getByLabelText('Kept only'))
    fireEvent.click(screen.getByLabelText('Show routine filings'))
    const button = screen.getByRole('button', { name: 'Filters (2 on)' })
    expect(button).toHaveAttribute('data-active', 'true')

    await vi.waitFor(() => {
      const urls = fetchMock.mock.calls.map(([url]) => url)
      expect(urls.some((u) => u.includes('keptOnly=true') && u.includes('includeNoisy=true'))).toBe(true)
    })
  })

  it('leaves off-topic news out until asked for it', async () => {
    const fetchMock = serveFeed([])
    renderFeed()
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalled())
    expect(fetchMock.mock.calls.some(([url]) => url.includes('includeOffTopic'))).toBe(false)

    fireEvent.click(screen.getByRole('button', { name: 'Filters' }))
    expect(screen.getByLabelText('Show off-topic news')).not.toBeChecked()
    fireEvent.click(screen.getByLabelText('Show off-topic news'))

    await vi.waitFor(() => {
      expect(fetchMock.mock.calls.some(([url]) => url.includes('includeOffTopic=true'))).toBe(true)
    })
  })

  it('closes the popover on Escape and on a click outside it', () => {
    serveFeed([])
    renderFeed()

    const button = screen.getByRole('button', { name: 'Filters' })
    fireEvent.click(button)
    fireEvent.keyDown(document, { key: 'Escape' })
    expect(screen.queryByLabelText('Kept only')).not.toBeInTheDocument()
    expect(button).toHaveFocus()

    fireEvent.click(button)
    fireEvent.pointerDown(screen.getByRole('searchbox', { name: 'Search news' }))
    expect(screen.queryByLabelText('Kept only')).not.toBeInTheDocument()
  })

  it('on a company page: Type, Filters and search only', () => {
    serveFeed([])
    renderFeed({ base: { symbol: 'VOD.L' }, showStatusFilter: false })

    expect(screen.getAllByRole('combobox').map((s) => s.getAttribute('aria-label'))).toEqual(['Type'])
    expect(screen.getByRole('button', { name: 'Filters' })).toBeInTheDocument()
    expect(screen.getByRole('searchbox', { name: 'Search news' })).toBeInTheDocument()
  })
})

describe('FeedList day groups', () => {
  afterEach(() => vi.useRealTimers())

  it('puts a heading before each London day, and shows only the time on each item', async () => {
    vi.useFakeTimers({ now: new Date('2026-12-14T10:00:00Z'), toFake: ['Date'] })
    serveFeed([
      feedItem('news-1', '2026-12-14T09:30:00Z', { title: 'This morning' }),
      feedItem('news-2', '2026-12-14T00:10:00Z', { title: 'Just after midnight' }),
      feedItem('news-3', '2026-12-13T23:50:00Z', { title: 'Late last night' }),
      feedItem('news-4', '2026-12-11T16:00:00Z', { title: 'Last week' }),
    ])
    renderFeed()

    await screen.findByText('This morning')
    const list = document.querySelector('ul.feed-items')!
    const rows = [...list.children].map((li) =>
      li.classList.contains('feed-day') ? `# ${li.textContent}` : li.querySelector('.feed-title')!.textContent,
    )
    expect(rows).toEqual([
      '# Today · Mon 14 Dec',
      'This morning',
      'Just after midnight',
      '# Yesterday · Sun 13 Dec',
      'Late last night',
      '# Fri 11 Dec',
      'Last week',
    ])
    expect(document.querySelectorAll('.feed-item')).toHaveLength(4)

    const time = screen.getByText('This morning').closest('li')!.querySelector('time')!
    expect(time).toHaveTextContent(/^09:30$/)
    expect(time).toHaveAttribute('dateTime', '2026-12-14T09:30:00Z')
    expect(time).toHaveAttribute('title', '14 Dec, 09:30')
  })
})

describe('FeedList AI summaries', () => {
  it('shows a labelled summary only where a filing has one', async () => {
    const at = new Date().toISOString()
    const summarised = feedItem('filing-1', at, {
      kind: 'FILING',
      title: 'Half-year results',
      aiSummary: 'Revenue rose 2%.',
    })
    const plain = feedItem('filing-2', at, { kind: 'FILING', title: 'Notice of results' })
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify({ items: [summarised, plain], nextCursor: null }))),
    )
    renderFeed()

    const row = (await screen.findByText('Half-year results')).closest('li')!
    expect(row).toHaveTextContent('Revenue rose 2%.')
    expect(screen.getAllByRole('img', { name: 'AI generated' })).toHaveLength(1)
  })
})

describe('FeedList AI triage', () => {
  it('flags and dims news that is only a passing mention, and folds other reports away', async () => {
    const item = feedItem('news-42', new Date().toISOString(), {
      title: 'FTSE closes higher',
      companies: [{ symbol: 'VOD.L', name: 'Vodafone', relevance: 0.6, aiRelevance: 'MENTION' }],
      also: [
        {
          id: 43,
          title: 'London shares rise',
          url: 'https://example.com/43',
          source: 'Reuters',
          publishedAt: new Date().toISOString(),
        },
      ],
    })
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify({ items: [item], nextCursor: null }))),
    )
    renderFeed()

    const row = (await screen.findByText('FTSE closes higher')).closest('.feed-item') as HTMLElement
    expect(row).toHaveClass('low-relevance')
    expect(row).toHaveTextContent('Only a passing mention of Vodafone.')
    expect(within(row).getByRole('img', { name: 'AI generated' })).toBeInTheDocument()
    expect(screen.queryByText('London shares rise')).not.toBeInTheDocument()
    fireEvent.click(within(row).getByRole('button', { name: '+1 more report' }))
    expect(screen.getByRole('link', { name: 'London shares rise' })).toBeInTheDocument()
  })

  it('shows the rating of relevant news without dimming it, company by company', async () => {
    const item = feedItem('news-44', new Date().toISOString(), {
      title: 'Grocers cut prices',
      companies: [
        { symbol: 'TSCO.L', name: 'Tesco', relevance: 0.9, aiRelevance: 'MAIN' },
        { symbol: 'ULVR.L', name: 'Unilever', relevance: 0.6, aiRelevance: 'AFFECTS' },
      ],
    })
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify({ items: [item], nextCursor: null }))),
    )
    renderFeed()

    const row = (await screen.findByText('Grocers cut prices')).closest('.feed-item') as HTMLElement
    expect(row).toHaveTextContent('Mainly about Tesco. Affects Unilever.')
    expect(row).not.toHaveClass('low-relevance')
  })

  it('says when an item is still waiting for its rating', async () => {
    const item = feedItem('news-45', new Date().toISOString(), { title: 'Fresh news', aiPending: true })
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify({ items: [item], nextCursor: null }))),
    )
    renderFeed()

    const row = (await screen.findByText('Fresh news')).closest('.feed-item') as HTMLElement
    expect(within(row).getByRole('img', { name: 'Waiting for AI rating' })).toHaveAttribute(
      'title',
      'Waiting for AI rating',
    )
    expect(within(row).queryByRole('img', { name: 'AI generated' })).not.toBeInTheDocument()
  })
})
