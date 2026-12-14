import type { FeedItem } from '../api/types'
import { timeAgo } from '../lib/format'
import { httpsUrl } from '../lib/links'

interface Props {
  items: FeedItem[]
  connected: boolean
}

/**
 * Scrolling strip of the latest relevant headlines and announcements. The list is rendered twice so
 * the CSS animation can loop seamlessly; hovering pauses it.
 */
export function NewsTicker({ items, connected }: Props) {
  if (items.length === 0) {
    return <div className="news-ticker empty">No recent news for your companies yet.</div>
  }
  return (
    <div className="news-ticker" aria-label="Latest news" data-live={connected}>
      <span
        className={`live-indicator ${connected ? 'on' : 'off'}`}
        title={connected ? 'Live updates on' : 'Reconnecting…'}
      >
        <span className="live-dot" aria-hidden="true" />
        <span className="live-label">{connected ? 'Live' : 'Offline'}</span>
      </span>
      <div className="news-ticker-viewport">
        <ul className="news-ticker-track">
          {[...items, ...items].map((item, i) => (
            <li
              key={`${item.key}-${i}`}
              className={`ticker-item ${item.kind.toLowerCase()}`}
              aria-hidden={i >= items.length}
            >
              {item.companies.slice(0, 2).map((c) => (
                <span key={c.symbol} className="ticker-symbol">
                  {c.symbol}
                </span>
              ))}
              {item.kind === 'FILING' && <span className="ticker-source">{item.source}</span>}
              <a href={httpsUrl(item.url)} target="_blank" rel="noopener noreferrer" className="ticker-title">
                {item.title}
              </a>
              <span className="ticker-age">{timeAgo(item.publishedAt)}</span>
            </li>
          ))}
        </ul>
      </div>
    </div>
  )
}
