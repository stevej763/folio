import { NavLink, Route, Routes } from 'react-router'
import { BackendStatus } from './components/BackendStatus'
import { MarketStrip } from './components/MarketStrip'
import { CompanyPage } from './pages/CompanyPage'
import { DashboardPage } from './pages/DashboardPage'
import { WatchlistPage } from './pages/WatchlistPage'

export default function App() {
  return (
    <>
      <header className="app-header">
        <nav>
          <NavLink to="/" end>
            Dashboard
          </NavLink>
          <NavLink to="/watchlist">Watchlist</NavLink>
        </nav>
        <MarketStrip />
        <BackendStatus />
      </header>
      <main>
        <Routes>
          <Route path="/" element={<DashboardPage />} />
          <Route path="/watchlist" element={<WatchlistPage />} />
          <Route path="/company/:symbol" element={<CompanyPage />} />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </>
  )
}
