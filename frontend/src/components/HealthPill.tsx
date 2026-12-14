import { NavLink } from 'react-router'
import { useSourceHealth } from '../hooks/useSourceHealth'

/** The header's link to the Status page, which says when sources or the daily email need attention. */
export function HealthPill() {
  const { level, count } = useSourceHealth()
  const label =
    count > 0
      ? `${count} ${count === 1 ? 'needs' : 'need'} attention`
      : level === 'error'
        ? 'Status unavailable'
        : 'Status'
  return (
    <NavLink
      to="/status"
      className="health-pill"
      data-level={level}
      aria-label={label.startsWith('Status') ? undefined : `Status: ${label}`}
    >
      <span className="health-dot" aria-hidden="true" />
      <span className="health-label">{label}</span>
    </NavLink>
  )
}
