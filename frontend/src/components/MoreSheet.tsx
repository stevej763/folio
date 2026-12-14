import { useEffect, useRef, type HTMLAttributes, type MouseEvent, type PointerEvent, type RefObject } from 'react'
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
 * trap, Escape and the inert page behind it; a tap on the backdrop closes it, and so does dragging
 * the top of the sheet (the handle and the user row) down. Keep `open` in useOpenUntilNavigate() so
 * that a route change closes it too.
 */
export function MoreSheet({ open, onClose }: Props) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = ref.current
    if (!dialog || typeof dialog.showModal !== 'function') return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  const drag = useDragToDismiss(ref)

  // The backdrop belongs to the dialog element itself: a click whose target is the dialog landed outside the sheet.
  function onClick(e: MouseEvent<HTMLDialogElement>) {
    if (e.target === e.currentTarget) onClose()
  }

  return (
    <dialog ref={ref} className="more-sheet" aria-label="More" onClose={onClose} onClick={onClick}>
      {open && <SheetContents onClose={onClose} drag={drag} />}
    </dialog>
  )
}

function SheetContents({ onClose, drag }: { onClose: () => void; drag: DragHandlers }) {
  const me = useMe().data
  const logout = useLogout()
  const broker = useTrading212Status().data
  const [projection] = useProjectionSettings()
  const username = me?.username ?? ''
  return (
    <div className="sheet-body">
      <div className="sheet-grab" data-testid="sheet-grab" {...drag}>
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

type DragHandlers = Pick<
  HTMLAttributes<HTMLDivElement>,
  'onPointerDown' | 'onPointerMove' | 'onPointerUp' | 'onPointerCancel'
>

/**
 * Letting go closes the sheet past this share of its height, or on a flick: this fast (px/ms)
 * downwards and at least FLICK_MIN_PX, so a nudge that happens to be quick doesn't count.
 */
const CLOSE_DISTANCE = 0.3
const CLOSE_VELOCITY = 0.5
const FLICK_MIN_PX = 48
const SETTLE_MS = 200

/**
 * Drag the sheet down by its top, following the finger, and close it on release once it has gone far
 * or fast enough; otherwise it springs back. Moves the dialog with an inline transform rather than
 * state, so a drag doesn't re-render the sheet.
 */
function useDragToDismiss(ref: RefObject<HTMLDialogElement | null>): DragHandlers {
  const drag = useRef<{ id: number; startY: number; lastY: number; lastT: number; velocity: number } | null>(null)
  const settling = useRef<{ timer: number; close: boolean } | null>(null)

  function settle(dialog: HTMLDialogElement, close: boolean) {
    const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
    // Close the dialog itself (its close event calls onClose) before dropping the transform, so the
    // sheet doesn't flash back up for a frame.
    const done = () => {
      settling.current = null
      if (close) dialog.close()
      dialog.style.transition = ''
      dialog.style.transform = ''
    }
    if (reduced) return done()
    dialog.style.transition = `transform ${SETTLE_MS}ms ease-out`
    dialog.style.transform = close ? 'translateY(100%)' : ''
    settling.current = { timer: window.setTimeout(done, SETTLE_MS), close }
  }

  return {
    onPointerDown(e: PointerEvent<HTMLDivElement>) {
      const dialog = ref.current
      if (!dialog || !e.isPrimary || e.button !== 0 || settling.current?.close) return
      // Caught while springing back: stop there and carry on from where it is.
      let offset = 0
      if (settling.current) {
        window.clearTimeout(settling.current.timer)
        settling.current = null
        offset = new DOMMatrix(getComputedStyle(dialog).transform).m42
      }
      e.currentTarget.setPointerCapture?.(e.pointerId)
      const startY = e.clientY - offset
      drag.current = { id: e.pointerId, startY, lastY: e.clientY, lastT: e.timeStamp, velocity: 0 }
      dialog.style.transition = 'none'
      dialog.style.transform = offset ? `translateY(${offset}px)` : ''
    },
    onPointerMove(e: PointerEvent<HTMLDivElement>) {
      const d = drag.current
      const dialog = ref.current
      if (!d || d.id !== e.pointerId || !dialog) return
      const dt = e.timeStamp - d.lastT
      if (dt > 0) d.velocity = (e.clientY - d.lastY) / dt
      d.lastY = e.clientY
      d.lastT = e.timeStamp
      dialog.style.transform = `translateY(${Math.max(0, e.clientY - d.startY)}px)`
    },
    onPointerUp(e: PointerEvent<HTMLDivElement>) {
      const d = drag.current
      const dialog = ref.current
      if (!d || d.id !== e.pointerId || !dialog) return
      drag.current = null
      const distance = Math.max(0, e.clientY - d.startY)
      if (distance === 0) {
        dialog.style.transition = ''
        dialog.style.transform = ''
        return
      }
      settle(
        dialog,
        distance > dialog.offsetHeight * CLOSE_DISTANCE || (d.velocity > CLOSE_VELOCITY && distance >= FLICK_MIN_PX),
      )
    },
    onPointerCancel(e: PointerEvent<HTMLDivElement>) {
      const d = drag.current
      if (!d || d.id !== e.pointerId || !ref.current) return
      drag.current = null
      settle(ref.current, false)
    },
  }
}

/** "All OK", or "N need attention" in amber (paused) or red (failing). */
function HealthBadge() {
  const { level, count } = useSourceHealth()
  const text =
    count > 0
      ? `${count} need${count === 1 ? 's' : ''} attention`
      : level === 'error'
        ? 'Unavailable'
        : level === 'ok'
          ? 'All OK'
          : 'Checking…'
  return (
    <span className="sheet-health" data-level={level}>
      <span className="sheet-health-dot" aria-hidden="true" />
      {text}
    </span>
  )
}
