import { useWatchlist } from '../api/hooks'
import { AddCompanyForm } from '../components/AddCompanyForm'
import { WatchlistTable } from '../components/WatchlistTable'

export function WatchlistPage() {
  const { data } = useWatchlist()
  const owned = data?.filter((w) => w.status === 'OWNED').length ?? 0
  return (
    <div className="page watchlist-page">
      <header className="page-header">
        <h1>Watchlist</h1>
        {data && data.length > 0 && (
          <p>
            {data.length} companies: {owned} owned, {data.length - owned} watching
          </p>
        )}
      </header>
      <AddCompanyForm />
      <section className="panel" aria-labelledby="companies-heading">
        <h2 id="companies-heading" className="panel-title">
          Companies
        </h2>
        <WatchlistTable />
      </section>
    </div>
  )
}
