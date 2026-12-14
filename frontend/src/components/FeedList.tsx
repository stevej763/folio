import { useState } from 'react'
import { Link } from 'react-router'
import { useBlockPublisher, useFeed, useKeepArticle } from '../api/hooks'
import type { FeedFilters, FeedItem } from '../api/types'
import { useDebounced } from '../hooks/useDebounced'
import { formatLondonTime } from '../lib/format'
import { httpsUrl } from '../lib/links'

interface Props {
  /** Fixed filters, e.g. one company on its page. */
  base?: FeedFilters
  showStatusFilter?: boolean
}

/** Filterable, paged list of news and filings for watchlist companies. */
export function FeedList({ base = {}, showStatusFilter = true }: Props) {
  const [status, setStatus] = useState<FeedFilters['status']>()
  const [market, setMarket] = useState<FeedFilters['market']>()
  const [weakMatches, setWeakMatches] = useState(false)
  const [keptOnly, setKeptOnly] = useState(false)
  const [include, setInclude] = useState<NonNullable<FeedFilters['include']>>('ALL')
  const [includeNoisy, setIncludeNoisy] = useState(false)
  const [text, setText] = useState('')
  const q = useDebounced(text, 400)

  const filters: FeedFilters = {
    ...base,
    status,
    market,
    include,
    includeNoisy,
    minRelevance: weakMatches ? 0.3 : undefined,
    keptOnly: keptOnly || undefined,
    q: q || undefined,
  }
  const feed = useFeed(filters)
  const items = feed.data?.pages.flatMap((p) => p.items) ?? []

  return (
    <section className="feed">
      <div className="feed-filters">
        <div className="filter-selects">
          {showStatusFilter && (
            <select
              aria-label="Market"
              value={market ?? ''}
              onChange={(e) => setMarket((e.target.value || undefined) as FeedFilters['market'])}
            >
              <option value="">London and US</option>
              <option value="UK">London only</option>
              <option value="US">US only</option>
            </select>
          )}
          {showStatusFilter && (
            <select
              aria-label="Companies"
              value={status ?? ''}
              onChange={(e) => setStatus((e.target.value || undefined) as FeedFilters['status'])}
            >
              <option value="">All companies</option>
              <option value="OWNED">Owned</option>
              <option value="WATCHING">Watching</option>
            </select>
          )}
          <select aria-label="Type" value={include} onChange={(e) => setInclude(e.target.value as typeof include)}>
            <option value="ALL">News and filings</option>
            <option value="NEWS">News only</option>
            <option value="FILINGS">Filings only (RNS, Companies House, SEC)</option>
          </select>
        </div>
        <div className="filter-toggles">
          <label className="chip">
            <input type="checkbox" checked={includeNoisy} onChange={(e) => setIncludeNoisy(e.target.checked)} /> Show
            routine filings
          </label>
          <label className="chip" title="Include articles a source tagged with the company, or that mention it only in passing">
            <input type="checkbox" checked={weakMatches} onChange={(e) => setWeakMatches(e.target.checked)} /> Weaker
            matches
          </label>
          <label className="chip" title="Articles you marked to keep; they are never removed by the 6-month clean-up">
            <input type="checkbox" checked={keptOnly} onChange={(e) => setKeptOnly(e.target.checked)} /> Kept only
          </label>
        </div>
        <input
          type="search"
          className="filter-search"
          placeholder="Search news…"
          aria-label="Search news"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
      </div>

      {feed.isPending && <p className="state state-loading">Loading…</p>}
      {feed.isError && <p className="state state-error">Could not load the feed.</p>}
      {!feed.isPending && !feed.isError && items.length === 0 && <p className="state state-empty">Nothing here yet.</p>}

      <ul className="feed-items">
        {items.map((item) => (
          <FeedRow key={item.key} item={item} />
        ))}
      </ul>

      {feed.hasNextPage && (
        <button type="button" className="load-more" onClick={() => feed.fetchNextPage()} disabled={feed.isFetchingNextPage}>
          {feed.isFetchingNextPage ? 'Loading…' : 'Load more'}
        </button>
      )}
    </section>
  )
}

function FeedRow({ item }: { item: FeedItem }) {
  const keep = useKeepArticle()
  const block = useBlockPublisher()
  const isNews = item.kind === 'NEWS'
  return (
    <li className={`feed-item ${item.kind.toLowerCase()}${item.noisy ? ' noisy' : ''}${item.kept ? ' kept' : ''}`}>
      <div className="feed-meta">
        <time dateTime={item.publishedAt}>{formatLondonTime(item.publishedAt)}</time>
        {item.companies.map((c) => (
          <Link key={c.symbol} to={`/company/${c.symbol}`} className="feed-symbol symbol" title={c.name}>
            {c.symbol}
          </Link>
        ))}
        <span className="feed-source">
          {item.kind === 'FILING' ? (
            <>
              <span className="source-badge">{item.source}</span> · {item.filingType}
            </>
          ) : (
            item.source
          )}
        </span>
      </div>
      <a href={httpsUrl(item.url)} target="_blank" rel="noopener noreferrer" className="feed-title">
        {item.title}
      </a>
      {item.summary && <p className="feed-summary">{truncate(item.summary, 280)}</p>}
      {isNews && (
        <div className="feed-actions">
          <button
            type="button"
            className="action-keep"
            aria-pressed={item.kept}
            disabled={keep.isPending}
            onClick={() => keep.mutate({ id: item.id, keep: !item.kept })}
            title="Kept articles are never removed by the 6-month clean-up"
          >
            {item.kept ? 'Kept' : 'Keep'}
          </button>
          {item.source && (
            <button
              type="button"
              className="action-block"
              disabled={block.isPending}
              onClick={() => {
                if (confirm(`Hide everything from ${item.source}? You can undo this on the Status page.`)) {
                  block.mutate(item.source!)
                }
              }}
            >
              Block {item.source}
            </button>
          )}
        </div>
      )}
    </li>
  )
}

function truncate(text: string, max: number): string {
  return text.length <= max ? text : `${text.slice(0, max - 1)}…`
}
