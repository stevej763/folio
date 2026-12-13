import { AddCompanyForm } from '../components/AddCompanyForm'
import { WatchlistTable } from '../components/WatchlistTable'

export function WatchlistPage() {
  return (
    <div className="watchlist-page">
      <h1>Watchlist</h1>
      <AddCompanyForm />
      <WatchlistTable />
    </div>
  )
}
