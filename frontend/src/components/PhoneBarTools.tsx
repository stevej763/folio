import { Link } from 'react-router'
import { useMe } from '../api/auth'
import { useHealth } from '../hooks/useHealth'
import { PulseIcon } from './icons'

/** The phone top bar's right-hand side (hidden on wider screens): a health link to Status, and Account. */
export function PhoneBarTools({ onAccount }: { onAccount: () => void }) {
  const { level, count } = useHealth()
  const me = useMe().data
  const label =
    count > 0
      ? `Status: ${count} to fix`
      : level === 'error'
        ? 'Status: unavailable'
        : level === 'ok'
          ? 'Status: all running'
          : 'Status'
  return (
    <div className="phone-tools">
      <Link to="/status" className="phone-icon-button phone-health" data-level={level} aria-label={label}>
        <PulseIcon />
        <span className="phone-health-dot" aria-hidden="true" />
      </Link>
      {me && (
        <button
          type="button"
          className="phone-icon-button phone-account"
          aria-label="Account and settings"
          aria-haspopup="dialog"
          onClick={onAccount}
        >
          <span className="phone-initial" aria-hidden="true">
            {me.username.charAt(0).toUpperCase()}
          </span>
        </button>
      )}
    </div>
  )
}
