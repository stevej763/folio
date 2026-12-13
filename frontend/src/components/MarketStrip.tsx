import { useIndices } from '../api/hooks'
import { changeClass, formatLevel, formatPercent, isLseOpen } from '../lib/format'

/** FTSE 100/250, GBP/USD and S&P 500, plus whether the LSE is trading. */
export function MarketStrip() {
  const { data, isError } = useIndices()
  const open = isLseOpen()
  return (
    <div className="market-strip" aria-label="Market overview">
      <span className={`lse-status ${open ? 'open' : 'closed'}`}>LSE {open ? 'open' : 'closed'}</span>
      {isError && <span>Market data unavailable</span>}
      {data?.map(({ symbol, label, quote }) => (
        <span key={symbol} className="market-index">
          <strong>{label}</strong> {formatLevel(quote?.price, symbol.endsWith('=X') ? 4 : 2)}{' '}
          <span className={changeClass(quote?.changePercent)}>{formatPercent(quote?.changePercent)}</span>
        </span>
      ))}
    </div>
  )
}
