import { ProjectionPanel } from '../components/ProjectionPanel'
import { ValueHistory } from '../components/ValueHistory'

/** Portfolio value over time, from nightly snapshots, and where it could go from here. */
export function PerformancePage() {
  return (
    <div className="page performance-page">
      <header className="page-header">
        <h1>Performance</h1>
        <p>Your Trading 212 portfolio over time, in GBP, and a projection from today.</p>
      </header>
      <ValueHistory />
      <ProjectionPanel />
    </div>
  )
}
