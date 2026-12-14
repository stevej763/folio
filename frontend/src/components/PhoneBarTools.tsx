import { Link } from 'react-router'
import { useMe } from '../api/auth'
import { useSourceHealth } from '../hooks/useSourceHealth'
import { PulseIcon } from './icons'

/** The phone top bar's right-hand side (hidden on wider screens): a health link to Status, and Account. */
export function PhoneBarTools({ onAccount }: { onAccount: () => void }) {
  const { level, count } = useSourceHealth()
  const me = useMe().data
  const label =
    count > 0
      ? `Status: ${count} ${count === 1 ? 'source needs' : 'sources need'} attention`
      : level === 'error'
        ? 'Status: unavailable'
        : level === 'ok'
          ? 'Status: all sources OK'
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
