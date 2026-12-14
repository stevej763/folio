import { lazy, Suspense } from 'react'
import { Link, NavLink, Route, Routes } from 'react-router'
import { AuthGate } from './components/AuthGate'
import { HealthPill } from './components/HealthPill'
import { MarketStrip } from './components/MarketStrip'
import { MoreSheet } from './components/MoreSheet'
import { PhoneBack } from './components/PhoneBack'
import { PhoneBarTools } from './components/PhoneBarTools'
import { TabBar } from './components/TabBar'
import { UserMenu } from './components/UserMenu'
import { Wordmark } from './components/Wordmark'
import { useOpenUntilNavigate } from './hooks/useOpenUntilNavigate'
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
      <Shell />
    </AuthGate>
  )
}

/**
 * Wide screens: wordmark, nav, health pill and account menu in the header. Phones (≤ 720 px): a slim
 * top bar (wordmark, health, account), a tab bar along the bottom, and the More sheet for the rest.
 */
function Shell() {
  const [moreOpen, setMoreOpen] = useOpenUntilNavigate()
  return (
      <div className="app-shell">
        <header className="app-header">
          <div className="app-bar">
            <Link to="/" className="app-home">
              <Wordmark />
            </Link>
            <PhoneBack />
            <nav className="app-nav" aria-label="Main">
              <NavLink to="/" end>
                Dashboard
              </NavLink>
              <NavLink to="/watchlist">Watchlist</NavLink>
              <NavLink to="/performance">Performance</NavLink>
              <NavLink to="/dividends">Dividends</NavLink>
            </nav>
            <div className="header-tools">
              <HealthPill />
              <UserMenu />
            </div>
            <PhoneBarTools onAccount={() => setMoreOpen(true)} />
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
        <TabBar onMore={() => setMoreOpen(true)} />
        <MoreSheet open={moreOpen} onClose={() => setMoreOpen(false)} />
      </div>
  )
}
