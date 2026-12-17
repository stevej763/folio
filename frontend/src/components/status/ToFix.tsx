import { Link } from 'react-router'
import { useRunProvider, useSyncBankHolidays, useTrading212Sync } from '../../api/hooks'
import { useHealth } from '../../hooks/useHealth'
import { formatLondonClock } from '../../lib/format'
import type { AttentionItem } from '../../lib/health'
import { StatePill } from './shared'

const STATE_LABEL: Record<string, string> = { errors: 'Error', paused: 'Paused' }

/** Everything the user can act on, errors first, each with the button or link that fixes it. */
export function ToFix() {
  const { level, items, rateLimited } = useHealth()
  const run = useRunProvider()
  const syncBroker = useTrading212Sync()
  const syncHolidays = useSyncBankHolidays()

  if (level === 'unknown') {
    return (
      <section className="panel" id="to-fix" aria-labelledby="to-fix-heading">
        <p id="to-fix-heading" className="state-loading">
          Checking…
        </p>
      </section>
    )
  }
  if (level === 'error' && items.length === 0) {
    return (
      <section className="panel" id="to-fix" aria-labelledby="to-fix-heading">
        <p id="to-fix-heading" className="state-error">
          Could not load the status.
        </p>
      </section>
    )
  }

  const resumes = rateLimited.flatMap((p) => (p.pausedUntil ? [p.pausedUntil] : [])).sort()
  const latest = resumes[resumes.length - 1]
  const names = rateLimited.map((p) => p.name)
  const note =
    rateLimited.length === 1
      ? `${names[0]} resumes at ${formatLondonClock(latest!)}.`
      : rateLimited.length > 1
        ? `${names.slice(0, -1).join(', ')} and ${names[names.length - 1]} resume by ${formatLondonClock(latest!)}.`
        : null
  const footer = note && (
    <p className="card-note">Rate limits clear on their own, so they are not listed here. {note}</p>
  )

  if (items.length === 0) {
    return (
      <section className="panel to-fix-clear" id="to-fix" aria-labelledby="to-fix-heading">
        <p id="to-fix-heading" className="to-fix-ok">
          <StatePill state="ok">OK</StatePill> Everything is running.
        </p>
        {footer}
      </section>
    )
  }

  function action(item: AttentionItem) {
    const a = item.action
    if (!a) return null
    switch (a.kind) {
      case 'run':
        return (
          <>
            <a href="#sources" className="to-fix-details">
              Details
            </a>
            <button type="button" disabled={run.isPending} onClick={() => run.mutate(a.provider)}>
              Run now
            </button>
          </>
        )
      case 'sync-broker':
        return (
          <button type="button" disabled={syncBroker.isPending} onClick={() => syncBroker.mutate()}>
            Sync now
          </button>
        )
      case 'sync-holidays':
        return (
          <button type="button" disabled={syncHolidays.isPending} onClick={() => syncHolidays.mutate()}>
            Sync bank holidays
          </button>
        )
      case 'link':
        return <Link to={a.to}>{a.label} ›</Link>
    }
  }

  return (
    <section className="panel to-fix" id="to-fix" aria-labelledby="to-fix-heading">
      <div className="panel-title">
        <h2 id="to-fix-heading">To fix ({items.length})</h2>
      </div>
      <ul className="to-fix-list">
        {items.map((item) => (
          <li key={item.id} data-level={item.level}>
            <StatePill state={item.state}>{STATE_LABEL[item.state] ?? item.state}</StatePill>
            <span className="to-fix-title">{item.title}</span>
            <span className="to-fix-detail">{item.detail}</span>
            <span className="to-fix-action">{action(item)}</span>
          </li>
        ))}
      </ul>
      {footer}
    </section>
  )
}
