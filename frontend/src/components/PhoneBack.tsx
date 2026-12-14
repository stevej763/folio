import { useMatch, useNavigate } from 'react-router'
import { BackIcon } from './icons'

/**
 * Phones, on a company page: Back and the symbol in place of the wordmark (hidden on wider screens).
 * Back goes to the previous page, or to the dashboard when the page was opened directly.
 */
export function PhoneBack() {
  const match = useMatch('/company/:symbol')
  const navigate = useNavigate()
  if (!match) return null
  const symbol = (match.params.symbol ?? '').toUpperCase()
  function back() {
    // react-router keeps the position in this tab's history as state.idx.
    const idx = (window.history.state as { idx?: number } | null)?.idx ?? 0
    if (idx > 0) navigate(-1)
    else navigate('/')
  }
  return (
    <div className="phone-back">
      <button type="button" className="phone-icon-button" aria-label="Back" onClick={back}>
        <BackIcon />
      </button>
      <span className="phone-back-symbol">{symbol}</span>
    </div>
  )
}
