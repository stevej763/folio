import { lazy, Suspense } from 'react'
import { Link, NavLink, Route, Routes } from 'react-router'
import { AuthGate } from './components/AuthGate'
import { MarketStrip } from './components/MarketStrip'
import { ThemeToggle } from './components/ThemeToggle'
import { UserMenu } from './components/UserMenu'
import { Wordmark } from './components/Wordmark'
import { AccountPage } from './pages/AccountPage'
import { CompanyPage } from './pages/CompanyPage'
import { DashboardPage } from './pages/DashboardPage'
import { DividendsPage } from './pages/DividendsPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { StatusPage } from './pages/StatusPage'
import { WatchlistPage } from './pages/WatchlistPage'

// Charts (Recharts) load only when this page is opened.
const PerformancePage = lazy(() => import('./pages/PerformancePage').then((m) => ({ default: m.PerformancePage })))

export default function App() {
  return (
    <AuthGate>
      <div className="app-shell">
        <header className="app-header">
          <div className="app-bar">
            <Link to="/" className="app-home">
              <Wordmark />
            </Link>
            <nav className="app-nav" aria-label="Main">
              <NavLink to="/" end>
                Dashboard
              </NavLink>
              <NavLink to="/watchlist">Watchlist</NavLink>
              <NavLink to="/performance">Performance</NavLink>
              <NavLink to="/dividends">Dividends</NavLink>
              <NavLink to="/status" className="nav-utility">
                Status
              </NavLink>
            </nav>
            <div className="header-tools">
              <ThemeToggle />
              <UserMenu />
            </div>
          </div>
          <div className="market-strip-row">
            <MarketStrip />
          </div>
        </header>
        <main className="app-main">
          <Routes>
            <Route path="/" element={<DashboardPage />} />
            <Route path="/watchlist" element={<WatchlistPage />} />
            <Route
              path="/performance"
              element={
                <Suspense fallback={<p className="state state-loading">Loading…</p>}>
                  <PerformancePage />
                </Suspense>
              }
            />
            <Route path="/dividends" element={<DividendsPage />} />
            <Route path="/company/:symbol" element={<CompanyPage />} />
            <Route path="/account" element={<AccountPage />} />
            <Route path="/status" element={<StatusPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        </main>
      </div>
    </AuthGate>
  )
}
