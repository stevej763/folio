import { usePortfolio, useTrading212Status } from '../api/hooks'
import { sumFigure } from '../lib/broker'
import { changeClass, formatMoney, formatPercent } from '../lib/format'
import { signed, summarise } from '../lib/summary'
import { BrokerSyncBar, SyncErrors } from './BrokerSyncBar'

/** The headline numbers above the holdings: what it's worth, how it moved today, and the gain overall. */
export function PortfolioSummary() {
  const { data, isPending } = usePortfolio()
  const broker = useTrading212Status().data
  const brokerConfigured = broker?.configured === true
  if (isPending) {
    return (
      <div className="portfolio-summary" aria-hidden="true">
        <dl className="summary-figures summary-skeleton">
          {['Value', 'Today', 'Total gain'].map((label) => (
            <div className="summary-figure" key={label}>
              <dt>{label}</dt>
              <dd>
                <span className="skeleton skeleton-summary" />
              </dd>
            </div>
          ))}
        </dl>
      </div>
    )
  }
  if (!data) return null
  if (data.holdings.length === 0) {
    // Nothing held yet: with Trading 212 set up, still show when it last synced.
    return brokerConfigured ? (
      <div className="portfolio-summary">
        <BrokerSyncBar />
      </div>
    ) : null
  }
  const s = summarise(data)
  const cash = brokerConfigured ? sumFigure(broker.accounts, (f) => f.cashAvailable) : null
  const realised = brokerConfigured ? sumFigure(broker.accounts, (f) => f.realisedProfitLoss) : null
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
        {cash && (
          <div className="summary-figure">
            <dt>Cash</dt>
            <dd className="num">{formatMoney(cash.amount, cash.currency)}</dd>
          </div>
        )}
        {realised && (
          <div className="summary-figure">
            <dt title="Profit or loss on shares already sold, from Trading 212">Realised</dt>
            <dd className={`num ${changeClass(realised.amount)}`}>
              {signed(formatMoney(realised.amount, realised.currency), realised.amount)}
            </dd>
          </div>
        )}
      </dl>
      {!s.complete && <p className="summary-note muted">Partial: some holdings have no price yet.</p>}
      {/* When it last synced is in the Holdings title bar; only failures show here. */}
      <SyncErrors />
    </div>
  )
}
