import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** A state as a dot and a word. `state` picks the colour (ok, errors, paused, limited, off, waiting). */
export function StatePill({ state, children }: { state: string; children: ReactNode }) {
  return (
    <span className="state-pill" data-state={state === 'syncing' ? 'waiting' : state}>
      {children}
    </span>
  )
}

/**
 * A status card's title bar: the name, a pill for the card's worst state, and on the right either muted
 * text or a link to the card's section on Settings.
 */
export function CardTitle({
  id,
  name,
  pills,
  meta,
  settings,
}: {
  id: string
  name: string
  pills?: ReactNode
  meta?: string
  settings?: { to: string; label: string }
}) {
  return (
    <div className="panel-title">
      <h2 id={id}>{name}</h2>
      {pills}
      {settings ? (
        <Link to={settings.to} className="panel-meta">
          {settings.label} ›
        </Link>
      ) : (
        meta && <span className="panel-meta">{meta}</span>
      )}
    </div>
  )
}
