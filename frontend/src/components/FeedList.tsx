import { Fragment, type ReactNode, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { useBlockPublisher, useFeed, useKeepArticle } from '../api/hooks'
import type { FeedFilters, FeedItem } from '../api/types'
import { useDebounced } from '../hooks/useDebounced'
import { useDisclosure } from '../hooks/useDisclosure'
import { PHONE, useMediaQuery } from '../hooks/useMediaQuery'
import { formatLondonClock, formatLondonDay, formatLondonTime, londonDayKey } from '../lib/format'
import { httpsUrl } from '../lib/links'
import { SearchIcon } from './icons'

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
  const phone = useMediaQuery(PHONE)
  const items = feed.data?.pages.flatMap((p) => p.items) ?? []

  const marketSelect = (
    <select
      aria-label="Market"
      value={market ?? ''}
      onChange={(e) => setMarket((e.target.value || undefined) as FeedFilters['market'])}
    >
      <option value="">All markets</option>
      <option value="UK">London only</option>
      <option value="US">US only</option>
    </select>
  )
  const companiesSelect = (
    <select
      aria-label="Companies"
      value={status ?? ''}
      onChange={(e) => setStatus((e.target.value || undefined) as FeedFilters['status'])}
    >
      <option value="">All companies</option>
      <option value="OWNED">Owned</option>
      <option value="WATCHING">Watching</option>
    </select>
  )
  const typeSelect = (
    <select aria-label="Type" value={include} onChange={(e) => setInclude(e.target.value as typeof include)}>
      <option value="ALL">News and filings</option>
      <option value="NEWS">News only</option>
      <option value="FILINGS">Filings only (RNS, Companies House, SEC)</option>
    </select>
  )
  const options: FilterOption[] = [
    {
      label: 'Show routine filings',
      checked: includeNoisy,
      onChange: setIncludeNoisy,
    },
    {
      label: 'Weaker matches',
      title: 'Include articles a source tagged with the company, or that mention it only in passing',
      checked: weakMatches,
      onChange: setWeakMatches,
    },
    {
      label: 'Kept only',
      title: 'Articles you marked to keep; they are never removed by the 6-month clean-up',
      checked: keptOnly,
      onChange: setKeptOnly,
    },
  ]
  const search = (
    <input
      type="search"
      className="filter-search"
      placeholder="Search news…"
      aria-label="Search news"
      value={text}
      onChange={(e) => setText(e.target.value)}
    />
  )

  return (
    <section className="feed">
      {phone ? (
        <PhoneFeedFilters
          selects={showStatusFilter ? [marketSelect, companiesSelect] : [typeSelect]}
          // On the dashboard Type moves into the panel; on a company page it stays in the row.
          typeSelect={showStatusFilter ? typeSelect : null}
          typeOn={showStatusFilter && include !== 'ALL'}
          options={options}
          search={search}
          searchOn={text.trim() !== ''}
          searchButton={!showStatusFilter}
        />
      ) : (
        <div className="feed-filters">
          <div className="filter-selects">
            {showStatusFilter && marketSelect}
            {showStatusFilter && companiesSelect}
            {typeSelect}
          </div>
          <FilterOptions options={options} />
          {search}
        </div>
      )}

      {feed.isPending && <p className="state state-loading">Loading…</p>}
      {feed.isError && <p className="state state-error">Could not load the feed.</p>}
      {!feed.isPending && !feed.isError && items.length === 0 && <p className="state state-empty">Nothing here yet.</p>}

      <ul className="feed-items">
        {items.map((item, i) => {
          const day = londonDayKey(item.publishedAt)
          const newDay = i === 0 || londonDayKey(items[i - 1].publishedAt) !== day
          return (
            <Fragment key={item.key}>
              {newDay && <li className="feed-day">{formatLondonDay(item.publishedAt)}</li>}
              <FeedRow item={item} />
            </Fragment>
          )
        })}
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
        <time dateTime={item.publishedAt} title={formatLondonTime(item.publishedAt)}>
          {formatLondonClock(item.publishedAt)}
        </time>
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

interface FilterOption {
  label: string
  title?: string
  checked: boolean
  onChange: (checked: boolean) => void
}

/** A Filters button with a count of the options that are on, opening a popover of checkboxes. */
function FilterOptions({ options }: { options: FilterOption[] }) {
  const popover = useDisclosure()
  const on = options.filter((o) => o.checked).length
  return (
    <div className="filter-menu">
      <button type="button" className="filter-button" data-active={on > 0} {...popover.buttonProps}>
        Filters{' '}
        {on > 0 && (
          <>
            <span className="filter-count" aria-hidden="true">
              {on}
            </span>
            <span className="visually-hidden">({on} on)</span>
          </>
        )}
        <svg className="filter-chevron" viewBox="0 0 12 12" aria-hidden="true">
          <path d="M3 4.5l3 3 3-3" />
        </svg>
      </button>
      {popover.open && (
        <div className="filter-popover" {...popover.panelProps}>
          {options.map((o) => (
            <label key={o.label} className="filter-option" title={o.title}>
              <input type="checkbox" checked={o.checked} onChange={(e) => o.onChange(e.target.checked)} /> {o.label}
            </label>
          ))}
        </div>
      )}
    </div>
  )
}

interface PhoneFiltersProps {
  /** Shown in the row: Market and Companies on the dashboard, Type on a company page. */
  selects: ReactNode[]
  /** Type, in the panel (dashboard only). */
  typeSelect: ReactNode | null
  typeOn: boolean
  options: FilterOption[]
  search: ReactNode
  searchOn: boolean
  /** A search button beside Filters that opens the panel with search focused (company page). */
  searchButton: boolean
}

/**
 * Phones: one row of 36 px controls and a Filters button with a count, opening a panel under the row
 * with the rest (Type on the dashboard, the three options, search).
 */
function PhoneFeedFilters({ selects, typeSelect, typeOn, options, search, searchOn, searchButton }: PhoneFiltersProps) {
  const panel = useDisclosure()
  const on = options.filter((o) => o.checked).length + (typeOn ? 1 : 0) + (searchOn ? 1 : 0)
  const focusSearch = useRef(false)
  const panelId = panel.panelProps.id
  const searchBox = () => document.getElementById(panelId)?.querySelector<HTMLInputElement>('input[type="search"]')
  useEffect(() => {
    if (!panel.open || !focusSearch.current) return
    focusSearch.current = false
    document.getElementById(panelId)?.querySelector<HTMLInputElement>('input[type="search"]')?.focus()
  }, [panel.open, panelId])
  return (
    <div className="phone-feed-filters">
      <div className="phone-filter-row">
        {selects.map((select, i) => (
          <Fragment key={i}>{select}</Fragment>
        ))}
        <button type="button" className="filter-button" data-active={on > 0} {...panel.buttonProps}>
          Filters{' '}
          {on > 0 && (
            <>
              <span className="filter-count" aria-hidden="true">
                {on}
              </span>
              <span className="visually-hidden">({on} on)</span>
            </>
          )}
          <svg className="filter-chevron" viewBox="0 0 12 12" aria-hidden="true">
            <path d="M3 4.5l3 3 3-3" />
          </svg>
        </button>
        {searchButton && (
          <button
            type="button"
            className="icon-filter-button"
            aria-label="Search news"
            onClick={() => {
              focusSearch.current = true
              if (panel.open) searchBox()?.focus()
              else panel.show()
            }}
          >
            <SearchIcon />
          </button>
        )}
      </div>
      {panel.open && (
        <div className="phone-filter-panel" {...panel.panelProps}>
          {typeSelect}
          {options.map((o) => (
            <label key={o.label} className="filter-option" title={o.title}>
              <input type="checkbox" checked={o.checked} onChange={(e) => o.onChange(e.target.checked)} /> {o.label}
            </label>
          ))}
          {search}
        </div>
      )}
    </div>
  )
}

function truncate(text: string, max: number): string {
  return text.length <= max ? text : `${text.slice(0, max - 1)}…`
}
