import type { KeyboardEvent } from 'react'
import { useSearchParams } from 'react-router'
import { usePortfolio } from '../api/hooks'
import type { Portfolio } from '../api/types'
import { BrokerSyncBar } from '../components/BrokerSyncBar'
import { FeedList } from '../components/FeedList'
import { HoldingsTable } from '../components/HoldingsTable'
import { NewsTicker } from '../components/NewsTicker'
import { PortfolioSummary } from '../components/PortfolioSummary'
import { useLiveTicker } from '../hooks/useLiveTicker'
import { changeClass, formatMoney, formatPercent } from '../lib/format'
import { signed, summarise } from '../lib/summary'

type View = 'holdings' | 'latest'

/**
 * Holdings and the Latest feed. Wide screens show both side by side; phones show one at a time, picked
 * with a Holdings | Latest switch kept in ?view= so it survives a reload and the back button.
 */
export function DashboardPage() {
  const ticker = useLiveTicker()
  const portfolio = usePortfolio().data
  const holdingsCount = portfolio?.holdings.length ?? 0
  const [params, setParams] = useSearchParams()
  const view: View = params.get('view') === 'latest' ? 'latest' : 'holdings'

  function show(next: View) {
    if (next === view) return
    setParams((p) => {
      const copy = new URLSearchParams(p)
      if (next === 'holdings') copy.delete('view')
      else copy.set('view', next)
      return copy
    })
  }

  // Tabs pattern: arrow keys move between the two tabs (and select them); only the selected one is in the Tab order.
  function onKeyDown(e: KeyboardEvent<HTMLDivElement>) {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return
    e.preventDefault()
    const next = view === 'holdings' ? 'latest' : 'holdings'
    show(next)
    document.getElementById(`view-tab-${next}`)?.focus()
  }

  return (
    <div className="dashboard" data-view={view}>
      <NewsTicker items={ticker.items} connected={ticker.connected} />
      {view === 'latest' && portfolio && holdingsCount > 0 && <PhoneSummary portfolio={portfolio} />}
      <div className="view-switch" role="tablist" aria-label="Dashboard view" onKeyDown={onKeyDown}>
        <button
          type="button"
          role="tab"
          id="view-tab-holdings"
          aria-selected={view === 'holdings'}
          tabIndex={view === 'holdings' ? 0 : -1}
          aria-controls="dashboard-holdings"
          onClick={() => show('holdings')}
        >
          Holdings {portfolio && <span className="view-count num">{holdingsCount}</span>}
        </button>
        <button
          type="button"
          role="tab"
          id="view-tab-latest"
          aria-selected={view === 'latest'}
          tabIndex={view === 'latest' ? 0 : -1}
          aria-controls="dashboard-latest"
          onClick={() => show('latest')}
        >
          Latest
        </button>
      </div>
      <div className="dashboard-grid">
        <section className="panel panel-holdings" id="dashboard-holdings" aria-labelledby="holdings-heading">
          <div className="panel-title">
            <h2 id="holdings-heading">Holdings</h2>
            {/* With no holdings yet, the summary shows the full sync line instead. */}
            {holdingsCount > 0 && (
              <div className="panel-meta">
                <BrokerSyncBar variant="title" />
              </div>
            )}
          </div>
          <div className="panel-body">
            <PortfolioSummary />
            <HoldingsTable />
          </div>
        </section>
        <section className="panel panel-feed" id="dashboard-latest" aria-labelledby="latest-heading">
          <h2 id="latest-heading" className="panel-title">
            Latest
          </h2>
          <div className="panel-body">
            <FeedList />
          </div>
        </section>
      </div>
    </div>
  )
}

/** Phones, on the Latest view: the portfolio's value and today's move in one line, as the figures are hidden. */
function PhoneSummary({ portfolio }: { portfolio: Portfolio }) {
  const s = summarise(portfolio)
  return (
    <p className="phone-summary">
      <span className="phone-summary-value num">{formatMoney(s.valueGbp, 'GBP')}</span>
      <span className={`num ${changeClass(s.dayChangeGbp)}`}>
        {signed(formatMoney(s.dayChangeGbp, 'GBP'), s.dayChangeGbp)} · {formatPercent(s.dayChangePercent)} today
      </span>
    </p>
  )
}
