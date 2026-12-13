import { FeedList } from '../components/FeedList'
import { HoldingsTable } from '../components/HoldingsTable'
import { NewsTicker } from '../components/NewsTicker'
import { useLiveTicker } from '../hooks/useLiveTicker'

export function DashboardPage() {
  const ticker = useLiveTicker()
  return (
    <div className="dashboard">
      <NewsTicker items={ticker.items} connected={ticker.connected} />
      <section>
        <h2>Holdings</h2>
        <HoldingsTable />
      </section>
      <section>
        <h2>Latest</h2>
        <FeedList />
      </section>
    </div>
  )
}
