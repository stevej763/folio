import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import {
  useBankHolidays,
  useEmailSettings,
  useIngestStatus,
  useSnapshotStatus,
  useStorage,
  useSummaryStatus,
  useTrading212Status,
  useTriageStatus,
} from '../api/hooks'
import { AiCard } from '../components/status/AiCard'
import { BrokerCard } from '../components/status/BrokerCard'
import { EmailsCard } from '../components/status/EmailsCard'
import { JobsCard } from '../components/status/JobsCard'
import { SourcesCard } from '../components/status/SourcesCard'
import { ToFix } from '../components/status/ToFix'

/** What the app is doing right now: every health state, last run, queue and count, and the buttons that fix problems. */
export function StatusPage() {
  return (
    <div className="page status-page">
      <header className="page-header">
        <h1>Status</h1>
        <p>
          What the app is doing right now. To change how anything works, go to <Link to="/settings">Settings</Link>.
        </p>
        <CheckedAgo />
      </header>
      <ToFix />
      <div className="status-grid">
        <BrokerCard />
        <EmailsCard />
        <SourcesCard />
        <AiCard />
        <JobsCard />
      </div>
    </div>
  )
}

/** "Checked 2 min ago": when the newest of the page's queries last got an answer. */
function CheckedAgo() {
  const updated = Math.max(
    useIngestStatus().dataUpdatedAt,
    useTrading212Status().dataUpdatedAt,
    useEmailSettings().dataUpdatedAt,
    useSummaryStatus().dataUpdatedAt,
    useTriageStatus().dataUpdatedAt,
    useBankHolidays().dataUpdatedAt,
    useSnapshotStatus().dataUpdatedAt,
    useStorage().dataUpdatedAt,
  )
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000)
    return () => window.clearInterval(timer)
  }, [])
  if (updated === 0) return null
  const minutes = Math.max(0, Math.floor((now - updated) / 60_000))
  return <span className="status-checked">{minutes < 1 ? 'Checked just now' : `Checked ${minutes} min ago`}</span>
}
