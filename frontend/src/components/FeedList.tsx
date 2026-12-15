import { Fragment, type KeyboardEvent, type ReactNode, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { useBlockPublisher, useFeed, useKeepArticle } from '../api/hooks'
import type { AiRelevance, FeedFilters, FeedItem } from '../api/types'
import { useDebounced } from '../hooks/useDebounced'
import { useDisclosure } from '../hooks/useDisclosure'
import { NO_HOVER, PHONE, useMediaQuery } from '../hooks/useMediaQuery'
import { formatLondonClock, formatLondonDay, formatLondonTime, londonDayKey } from '../lib/format'
import { httpsUrl } from '../lib/links'
import { AiText } from './AiText'
import { AiPendingIcon, MoreIcon, SearchIcon } from './icons'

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
  const [offTopic, setOffTopic] = useState(false)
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
    includeOffTopic: offTopic || undefined,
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
      label: 'Show off-topic news',
      title: 'News the AI rates as only a passing mention of the company, or not about it',
      checked: offTopic,
      onChange: setOffTopic,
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
        <button
          type="button"
          className="load-more"
          onClick={() => feed.fetchNextPage()}
          disabled={feed.isFetchingNextPage}
        >
          {feed.isFetchingNextPage ? 'Loading…' : 'Load more'}
        </button>
      )}
    </section>
  )
}

function FeedRow({ item }: { item: FeedItem }) {
  const keep = useKeepArticle()
  const block = useBlockPublisher()
  // Touch screens can't reveal the actions on hover: they sit behind a ⋯ menu instead.
  const touch = useMediaQuery(NO_HOVER)
  const isNews = item.kind === 'NEWS'
  const toggleKeep = () => keep.mutate({ id: item.id, keep: !item.kept })
  const blockSource = () => {
    if (confirm(`Hide everything from ${item.source}? You can undo this on the Status page.`)) {
      block.mutate(item.source!)
    }
  }
  const rating = isNews ? aiRating(item) : null
  const [showAlso, setShowAlso] = useState(false)
  const classes = [
    'feed-item',
    item.kind.toLowerCase(),
    item.noisy && 'noisy',
    item.kept && 'kept',
    isNews && lowRelevance(item) && 'low-relevance',
  ]
  return (
    <li className={classes.filter(Boolean).join(' ')}>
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
        {item.aiPending && (
          <span className="ai-pending" role="img" aria-label="Waiting for AI rating" title="Waiting for AI rating">
            <AiPendingIcon />
          </span>
        )}
        {touch && item.kept && <span className="kept-tag">Kept</span>}
      </div>
      <a href={httpsUrl(item.url)} target="_blank" rel="noopener noreferrer" className="feed-title">
        {item.title}
      </a>
      {item.summary && <p className="feed-summary">{truncate(item.summary, 280)}</p>}
      {item.aiSummary && <AiText>{item.aiSummary}</AiText>}
      {rating && <AiText>{rating}</AiText>}
      {item.also.length > 0 && (
        <div className="feed-also">
          <button type="button" aria-expanded={showAlso} onClick={() => setShowAlso(!showAlso)}>
            +{item.also.length} more {item.also.length === 1 ? 'report' : 'reports'}
          </button>
          {showAlso && (
            <ul>
              {item.also.map((other) => (
                <li key={other.id}>
                  <time dateTime={other.publishedAt} title={formatLondonTime(other.publishedAt)}>
                    {formatLondonClock(other.publishedAt)}
                  </time>{' '}
                  <span className="feed-source">{other.source}</span>{' '}
                  <a href={httpsUrl(other.url)} target="_blank" rel="noopener noreferrer">
                    {other.title}
                  </a>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
      {isNews && touch && (
        <ActionsMenu
          title={item.title}
          kept={item.kept}
          source={item.source}
          busy={keep.isPending || block.isPending}
          onKeep={toggleKeep}
          onBlock={blockSource}
        />
      )}
      {isNews && !touch && (
        <div className="feed-actions">
          <button
            type="button"
            className="action-keep"
            aria-pressed={item.kept}
            disabled={keep.isPending}
            onClick={toggleKeep}
            title="Kept articles are never removed by the 6-month clean-up"
          >
            {item.kept ? 'Kept' : 'Keep'}
          </button>
          {item.source && (
            <button type="button" className="action-block" disabled={block.isPending} onClick={blockSource}>
              Block {item.source}
            </button>
          )}
        </div>
      )}
    </li>
  )
}

interface ActionsMenuProps {
  title: string
  kept: boolean
  source: string | null
  busy: boolean
  onKeep: () => void
  onBlock: () => void
}

/** Touch: a ⋯ button at the item's top right, opening Keep / Unkeep and Block <source>. */
function ActionsMenu({ title, kept, source, busy, onKeep, onBlock }: ActionsMenuProps) {
  const menu = useDisclosure()
  const menuId = menu.panelProps.id
  // Opening moves focus to the first item; arrow keys move between items.
  useEffect(() => {
    if (menu.open) document.getElementById(menuId)?.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus()
  }, [menu.open, menuId])
  function onKeyDown(e: KeyboardEvent<HTMLDivElement>) {
    if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return
    e.preventDefault()
    const items = [...e.currentTarget.querySelectorAll<HTMLButtonElement>('[role="menuitem"]')]
    const at = items.indexOf(document.activeElement as HTMLButtonElement)
    items[(at + (e.key === 'ArrowDown' ? 1 : items.length - 1)) % items.length]?.focus()
  }
  return (
    <div className="feed-menu">
      <button
        type="button"
        className="feed-menu-button"
        aria-label={`Actions for ${title}`}
        aria-haspopup="menu"
        {...menu.buttonProps}
      >
        <MoreIcon />
      </button>
      {menu.open && (
        <div
          className="feed-menu-items"
          role="menu"
          aria-label={`Actions for ${title}`}
          onKeyDown={onKeyDown}
          {...menu.panelProps}
        >
          <button
            type="button"
            role="menuitem"
            className="action-keep"
            disabled={busy}
            onClick={() => {
              menu.close()
              onKeep()
            }}
            title="Kept articles are never removed by the 6-month clean-up"
          >
            {kept ? 'Unkeep' : 'Keep'}
          </button>
          {source && (
            <button
              type="button"
              role="menuitem"
              className="action-block"
              disabled={busy}
              onClick={() => {
                menu.close()
                onBlock()
              }}
            >
              Block {source}
            </button>
          )}
        </div>
      )}
    </div>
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
 * with the rest (Type on the dashboard, the options, search).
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

/** How each of the AI's levels reads, in the order they are listed. */
const AI_RATINGS: [AiRelevance, (names: string) => string][] = [
  ['MAIN', (names) => `Mainly about ${names}.`],
  ['AFFECTS', (names) => `Affects ${names}.`],
  ['MENTION', (names) => `Only a passing mention of ${names}.`],
  ['UNRELATED', (names) => `Not about ${names}.`],
]

/** The AI's rating of an item against the companies shown on it; null if it hasn't judged any. */
function aiRating({ companies }: FeedItem): string | null {
  const lines = AI_RATINGS.flatMap(([level, text]) => {
    const names = companies.filter((c) => c.aiRelevance === level).map((c) => c.name)
    return names.length > 0 ? [text(names.join(' and '))] : []
  })
  return lines.length > 0 ? lines.join(' ') : null
}

/** Whether the AI thinks an item isn't really news about any company shown on it. */
function lowRelevance({ companies }: FeedItem): boolean {
  return companies.every((c) => c.aiRelevance === 'MENTION' || c.aiRelevance === 'UNRELATED')
}

function truncate(text: string, max: number): string {
  return text.length <= max ? text : `${text.slice(0, max - 1)}…`
}
