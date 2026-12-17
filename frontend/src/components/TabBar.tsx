import { NavLink, useLocation } from 'react-router'
import { DashboardIcon, DividendsIcon, MoreIcon, PerformanceIcon, WatchlistIcon } from './icons'

/** Routes reached from the More sheet: More shows as the current tab on them. */
const MORE_ROUTES = /^\/(status|settings|company\/)/

/** Phone navigation (≤ 720 px; hidden on wider screens): four pages, then More, along the bottom. */
export function TabBar({ onMore }: { onMore: () => void }) {
  const { pathname } = useLocation()
  const moreActive = MORE_ROUTES.test(pathname)
  return (
    <nav className="tab-bar" aria-label="Main">
      <NavLink to="/" end>
        <DashboardIcon />
        <span>Dashboard</span>
      </NavLink>
      <NavLink to="/watchlist">
        <WatchlistIcon />
        <span>Watchlist</span>
      </NavLink>
      <NavLink to="/performance">
        <PerformanceIcon />
        <span>Performance</span>
      </NavLink>
      <NavLink to="/dividends">
        <DividendsIcon />
        <span>Dividends</span>
      </NavLink>
      <button
        type="button"
        className={moreActive ? 'active' : undefined}
        aria-current={moreActive ? 'page' : undefined}
        aria-haspopup="dialog"
        onClick={onMore}
      >
        <MoreIcon />
        <span>More</span>
      </button>
    </nav>
  )
}
