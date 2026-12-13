import { NavLink, Route, Routes } from 'react-router'
import { AuthGate } from './components/AuthGate'
import { MarketStrip } from './components/MarketStrip'
import { UserMenu } from './components/UserMenu'
import { AccountPage } from './pages/AccountPage'
import { CompanyPage } from './pages/CompanyPage'
import { DashboardPage } from './pages/DashboardPage'
import { StatusPage } from './pages/StatusPage'
import { WatchlistPage } from './pages/WatchlistPage'

export default function App() {
  return (
    <AuthGate>
      <header className="app-header">
        <nav>
          <NavLink to="/" end>
            Dashboard
          </NavLink>
          <NavLink to="/watchlist">Watchlist</NavLink>
          <NavLink to="/status">Status</NavLink>
        </nav>
        <MarketStrip />
        <UserMenu />
      </header>
      <main>
        <Routes>
          <Route path="/" element={<DashboardPage />} />
          <Route path="/watchlist" element={<WatchlistPage />} />
          <Route path="/company/:symbol" element={<CompanyPage />} />
          <Route path="/account" element={<AccountPage />} />
          <Route path="/status" element={<StatusPage />} />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </AuthGate>
  )
}
