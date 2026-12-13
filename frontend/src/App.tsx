import { NavLink, Route, Routes } from 'react-router'
import { BackendStatus } from './components/BackendStatus'
import { DashboardPage } from './pages/DashboardPage'
import { WatchlistPage } from './pages/WatchlistPage'

export default function App() {
  return (
    <>
      <header>
        <nav>
          <NavLink to="/">Dashboard</NavLink> | <NavLink to="/watchlist">Watchlist</NavLink>
        </nav>
        <BackendStatus />
      </header>
      <main>
        <Routes>
          <Route path="/" element={<DashboardPage />} />
          <Route path="/watchlist" element={<WatchlistPage />} />
        </Routes>
      </main>
    </>
  )
}
