import { useIndices } from '../api/hooks'
import { changeClass, formatLevel, formatPercent, isLseOpen } from '../lib/format'

/** FTSE 100/250, GBP/USD and S&P 500, plus whether the LSE is trading. */
export function MarketStrip() {
  const { data, isError } = useIndices()
  const open = isLseOpen()
  return (
    <div className="market-strip" aria-label="Market overview">
      <span className={`lse-status ${open ? 'open' : 'closed'}`}>
        <span className="status-dot" aria-hidden="true" />
        LSE {open ? 'open' : 'closed'}
      </span>
      {isError && <span className="market-unavailable muted">Market data unavailable</span>}
      {data && data.length > 0 && (
        <ul className="market-indices">
          {data.map(({ symbol, label, quote }) => (
            <li key={symbol} className="market-index">
              <span className="market-label">{label}</span>{' '}
              <span className="market-level num">{formatLevel(quote?.price, symbol.endsWith('=X') ? 4 : 2)}</span>{' '}
              <span className={`market-change num ${changeClass(quote?.changePercent)}`}>
                {formatPercent(quote?.changePercent)}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
