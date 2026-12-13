import { usePortfolio } from '../api/hooks'
import { changeClass, formatMoney, formatPercent } from '../lib/format'
import { signed, summarise } from '../lib/summary'

/** The headline numbers above the holdings: what it's worth, how it moved today, and the gain overall. */
export function PortfolioSummary() {
  const { data } = usePortfolio()
  if (!data || data.holdings.length === 0) return null
  const s = summarise(data)
  return (
    <div className="portfolio-summary">
      <dl className="summary-figures">
        <div className="summary-figure summary-value">
          <dt>Value</dt>
          <dd className="num">{formatMoney(s.valueGbp, 'GBP')}</dd>
        </div>
        <div className="summary-figure">
          <dt>Today</dt>
          <dd className={`num ${changeClass(s.dayChangeGbp)}`}>
            {signed(formatMoney(s.dayChangeGbp, 'GBP'), s.dayChangeGbp)}{' '}
            <span className="summary-percent">{formatPercent(s.dayChangePercent)}</span>
          </dd>
        </div>
        <div className="summary-figure">
          <dt>Total gain</dt>
          <dd className={`num ${changeClass(s.gainGbp)}`}>
            {signed(formatMoney(s.gainGbp, 'GBP'), s.gainGbp)}{' '}
            <span className="summary-percent">{formatPercent(s.gainPercent)}</span>
          </dd>
        </div>
      </dl>
      {!s.complete && <p className="summary-note muted">Partial: some holdings have no price yet.</p>}
    </div>
  )
}
