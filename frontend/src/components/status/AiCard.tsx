import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { useSummaryStatus, useTriageStatus } from '../../api/hooks'
import { formatCompact, formatLondonClock } from '../../lib/format'
import { worstState } from '../../lib/health'
import { CardTitle, StatePill } from './shared'

interface Feature {
  name: string
  enabled: boolean
  configured: boolean
  pending: number
  lastError: string | null
  pausedUntil: string | null
  today: ReactNode
  cost: number
}

function featureState(f: Feature): { key: 'off' | 'paused' | 'errors' | 'ok'; label: string } {
  if (!f.enabled || !f.configured) return { key: 'off', label: 'Off' }
  if (f.pausedUntil) return { key: 'paused', label: 'Paused' }
  if (f.lastError) return { key: 'errors', label: 'Errors' }
  return { key: 'ok', label: 'OK' }
}

/** Why a feature is off, and where to change that. */
function AiOff({ configured }: { configured: boolean }) {
  return configured ? (
    <>
      Off. <Link to="/settings#ai">Switch on in Settings</Link>
    </>
  ) : (
    <>
      Off. Add <code>ANTHROPIC_API_KEY</code> to <code>.env</code> and restart, then{' '}
      <Link to="/settings#ai">switch it on in Settings</Link>.
    </>
  )
}

/** The AI features: the queue, today's use against its caps and cost, and anything wrong. */
export function AiCard() {
  const summaries = useSummaryStatus().data
  const triage = useTriageStatus().data
  if (!summaries || !triage) return null
  const features: Feature[] = [
    {
      name: 'Filing summaries',
      ...summaries,
      today: `${summaries.today.filings} / ${summaries.today.filingCap} filings`,
      cost: summaries.today.estimatedCostUsd,
    },
    {
      name: 'News triage',
      ...triage,
      today: `${formatCompact(triage.today.inputTokens + triage.today.outputTokens)} / ${formatCompact(triage.today.tokenCap)} tokens`,
      cost: triage.today.estimatedCostUsd,
    },
  ]
  const states = features.map(featureState)
  const on = states.filter((s) => s.key !== 'off')
  const worst = worstState(on.map((s) => s.key))
  const active = features.filter((f) => f.enabled && f.configured)
  const models = new Set(active.map((f) => (f === features[0] ? summaries.model : triage.model)))
  return (
    <section className="panel status-card" id="ai" aria-labelledby="ai-heading">
      <CardTitle
        id="ai-heading"
        name="AI"
        pills={
          worst ? (
            <StatePill state={worst}>{on.find((s) => s.key === worst)!.label}</StatePill>
          ) : (
            <StatePill state="off">Off</StatePill>
          )
        }
        settings={{ to: '/settings#ai', label: 'AI settings' }}
      />
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th scope="col">Feature</th>
              <th scope="col">State</th>
              <th scope="col" className="num">
                Waiting
              </th>
              <th scope="col" className="num">
                Today
              </th>
              <th scope="col" className="num">
                Cost
              </th>
            </tr>
          </thead>
          <tbody>
            {features.map((f, i) => {
              const state = states[i]!
              return (
                <tr key={f.name} data-state={state.key}>
                  <th scope="row" className="source-name">
                    {f.name}
                  </th>
                  <td>
                    <StatePill state={state.key}>{state.label}</StatePill>
                  </td>
                  {state.key === 'off' ? (
                    <td colSpan={3} className="muted">
                      <AiOff configured={f.configured} />
                    </td>
                  ) : (
                    <>
                      <td className="num">{f.pending.toLocaleString('en-GB')}</td>
                      <td className="num">{f.today}</td>
                      <td className="num">${f.cost.toFixed(2)}</td>
                    </>
                  )}
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <div className="card-note">
        {summaries.enabled && summaries.configured && (
          <p>
            Filing summaries: {summaries.done} done, {summaries.skipped} skipped, {summaries.failed} failed.
            {models.size === 1 && ` Model: ${[...models][0]}.`}
          </p>
        )}
        {models.size > 1 && (
          <p>
            Models: {summaries.model} for summaries, {triage.model} for triage.
          </p>
        )}
        {active.map((f) =>
          f.pausedUntil ? (
            <p key={f.name}>
              {f.name} paused until {formatLondonClock(f.pausedUntil)}: the Claude API account is out of credit.
            </p>
          ) : f.lastError ? (
            <p key={f.name} className="status-error-line">
              {f.name}: {f.lastError}
            </p>
          ) : null,
        )}
      </div>
    </section>
  )
}
