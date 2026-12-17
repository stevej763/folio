import { NavLink } from 'react-router'
import { useHealth } from '../hooks/useHealth'

/** The header's link to the Status page: "All running", or how many problems the user can fix. */
export function HealthPill() {
  const { level, count } = useHealth()
  const label =
    count > 0 ? `${count} to fix` : level === 'error' ? 'Status unavailable' : level === 'ok' ? 'All running' : 'Status'
  const aria =
    count > 0
      ? `Status: ${count} to fix`
      : level === 'error'
        ? 'Status: unavailable'
        : level === 'ok'
          ? 'Status: all running'
          : undefined
  return (
    <NavLink to="/status" className="health-pill" data-level={level} aria-label={aria}>
      <span className="health-dot" aria-hidden="true" />
      <span className="health-label">{label}</span>
    </NavLink>
  )
}
