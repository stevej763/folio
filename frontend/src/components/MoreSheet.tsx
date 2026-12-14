import { useEffect, useRef, type MouseEvent } from 'react'
import { Link } from 'react-router'
import { useLogout, useMe } from '../api/auth'
import { useTrading212Status } from '../api/hooks'
import { useProjectionSettings } from '../hooks/useProjectionSettings'
import { useSourceHealth } from '../hooks/useSourceHealth'
import { accountNames } from '../lib/broker'
import { ChevronRightIcon, PulseIcon, SignOutIcon, SlidersIcon, ThemeIcon, UserIcon } from './icons'
import { ThemeToggle } from './ThemeToggle'

interface Props {
  open: boolean
  onClose: () => void
}

/**
 * Phone only: everything that isn't one of the four main tabs (Status, Account, projection settings,
 * theme, Sign out), in a sheet pinned to the bottom of the screen. A modal <dialog> gives the focus
 * trap, Escape and the inert page behind it; a tap on the backdrop closes it. Keep `open` in
 * useOpenUntilNavigate() so that a route change closes it too.
 */
export function MoreSheet({ open, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = ref.current
    if (!dialog || typeof dialog.showModal !== 'function') return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  // The backdrop belongs to the dialog element itself: a click whose target is the dialog landed outside the sheet.
  function onClick(e: MouseEvent<HTMLDialogElement>) {
    if (e.target === e.currentTarget) onClose()
  }

  return (
    <dialog ref={ref} className="more-sheet" aria-label="More" onClose={onClose} onClick={onClick}>
      {open && <SheetContents onClose={onClose} />}
    </dialog>
  )
}

function SheetContents({ onClose }: { onClose: () => void }) {
  const me = useMe().data
  const logout = useLogout()
  const broker = useTrading212Status().data
  const [projection] = useProjectionSettings()
  const username = me?.username ?? ''
  return (
    <div className="sheet-body">
      <div className="sheet-handle" aria-hidden="true" />
      <div className="sheet-user">
        <span className="sheet-initial" aria-hidden="true">
          {username.charAt(0).toUpperCase()}
        </span>
        <div>
          <p className="sheet-username">{username}</p>
          {broker?.configured && <p className="sheet-accounts">Trading 212 · {accountNames(broker)}</p>}
        </div>
      </div>
      <ul className="sheet-rows">
        <li>
          <Link to="/status" className="sheet-row" onClick={onClose}>
            <PulseIcon />
            <span className="sheet-label">Status</span>
            <HealthBadge />
            <ChevronRightIcon />
          </Link>
        </li>
        <li>
          <Link to="/account" className="sheet-row" onClick={onClose}>
            <UserIcon />
            <span className="sheet-label">Account and password</span>
            <ChevronRightIcon />
          </Link>
        </li>
        <li>
          <Link to="/account#projection" className="sheet-row" onClick={onClose}>
            <SlidersIcon />
            <span className="sheet-label">Projection settings</span>
            <span className="sheet-aside num" title="Low, expected and high annual returns">
              {projection.low} / {projection.expected} / {projection.high}%
            </span>
            <ChevronRightIcon />
          </Link>
        </li>
        <li className="sheet-row sheet-theme">
          <ThemeIcon />
          <span className="sheet-label">Theme</span>
          <ThemeToggle />
        </li>
        <li>
          <button
            type="button"
            className="sheet-row sheet-sign-out"
            onClick={() => logout.mutate()}
            disabled={logout.isPending}
          >
            <SignOutIcon />
            <span className="sheet-label">Sign out</span>
          </button>
        </li>
      </ul>
    </div>
  )
}

/** "All OK", or "N need attention" in amber (paused) or red (failing). */
function HealthBadge() {
  const { level, count } = useSourceHealth()
  const text =
    count > 0 ? `${count} need${count === 1 ? 's' : ''} attention` : level === 'error' ? 'Unavailable' : level === 'ok' ? 'All OK' : 'Checking…'
  return (
    <span className="sheet-health" data-level={level}>
      <span className="sheet-health-dot" aria-hidden="true" />
      {text}
    </span>
  )
}
