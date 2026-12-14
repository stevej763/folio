import { usePortfolio } from '../api/hooks'
import { BrokerSyncBar } from '../components/BrokerSyncBar'
import { FeedList } from '../components/FeedList'
import { HoldingsTable } from '../components/HoldingsTable'
import { NewsTicker } from '../components/NewsTicker'
import { PortfolioSummary } from '../components/PortfolioSummary'
import { useLiveTicker } from '../hooks/useLiveTicker'

export function DashboardPage() {
  const ticker = useLiveTicker()
  const hasHoldings = (usePortfolio().data?.holdings.length ?? 0) > 0
  return (
    <div className="dashboard">
      <NewsTicker items={ticker.items} connected={ticker.connected} />
      <div className="dashboard-grid">
        <section className="panel panel-holdings" aria-labelledby="holdings-heading">
          <div className="panel-title">
            <h2 id="holdings-heading">Holdings</h2>
            {/* With no holdings yet, the summary shows the full sync line instead. */}
            {hasHoldings && (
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
        <section className="panel panel-feed" aria-labelledby="latest-heading">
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
