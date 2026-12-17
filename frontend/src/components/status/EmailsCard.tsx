import { useBankHolidays, useEmailSettings } from '../../api/hooks'
import type { EmailKind } from '../../api/types'
import { EMAIL_NAMES, formatDay, nextSend, ROUNDUPS } from '../../lib/emails'
import { formatLondonTime } from '../../lib/format'
import { anyEmailFailing, emailState, worstState } from '../../lib/health'
import { CardTitle, StatePill } from './shared'

const KINDS: EmailKind[] = ['DAILY', ...ROUNDUPS.map((r) => r.kind)]

/** The emails: whether each one's last send worked, and when it goes out next. */
export function EmailsCard() {
  const { data } = useEmailSettings()
  const holidays = useBankHolidays().data
  if (!data) return null
  const rows = KINDS.map((kind) => {
    const record = kind === 'DAILY' ? data : data.roundups?.find((r) => r.kind === kind)
    return record ? { kind, record, state: emailState(data, record), next: nextSend(kind, data, holidays) } : null
  }).filter((r) => r !== null)
  const on = rows.filter((r) => r.state.key !== 'off')
  const worst = worstState(on.map((r) => r.state.key))
  const soonest = rows
    .flatMap((r) => (r.next ? [{ kind: r.kind, ...r.next }] : []))
    .sort((a, b) => a.day.localeCompare(b.day))[0]
  return (
    <section className="panel status-card" id="emails" aria-labelledby="emails-heading">
      <CardTitle
        id="emails-heading"
        name="Emails"
        pills={
          worst ? (
            <StatePill state={worst}>{on.find((r) => r.state.key === worst)!.state.label}</StatePill>
          ) : (
            <StatePill state="off">Off</StatePill>
          )
        }
        settings={{ to: '/settings#email', label: 'Email settings' }}
      />
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th scope="col">Email</th>
              <th scope="col">State</th>
              <th scope="col">Last sent</th>
              <th scope="col">Next</th>
            </tr>
          </thead>
          <tbody>
            {rows.map(({ kind, record, state, next }) => (
              <EmailRow key={kind} name={EMAIL_NAMES[kind]} record={record} state={state} next={next?.label} />
            ))}
          </tbody>
        </table>
      </div>
      <p className="card-note">
        {holidays && holidays.known === 0 ? 'No bank holidays known yet.' : 'Skips bank holidays.'}
        {soonest && ` Next: ${EMAIL_NAMES[soonest.kind]}, ${soonest.label}.`}
        {anyEmailFailing(data) && ' A failed send is tried again every 15 minutes for 4 hours after the send time.'}
      </p>
    </section>
  )
}

function EmailRow({
  name,
  record,
  state,
  next,
}: {
  name: string
  record: { enabled: boolean; lastSentOn: string | null; lastAttemptAt: string | null; lastError: string | null }
  state: { key: string; label: string }
  next?: string
}) {
  const off = state.key === 'off'
  return (
    <>
      <tr data-state={state.key}>
        <th scope="row" className="source-name">
          {name}
        </th>
        <td>
          <StatePill state={state.key}>{state.label}</StatePill>
        </td>
        <td className="muted">{off ? '–' : record.lastSentOn ? formatDay(record.lastSentOn) : 'never'}</td>
        <td className="muted">{next ?? '–'}</td>
      </tr>
      {state.key === 'errors' && record.lastError && (
        <tr className="error-row">
          <td colSpan={4}>
            {record.lastError}
            {record.lastAttemptAt && <span className="muted"> ({formatLondonTime(record.lastAttemptAt)})</span>}
          </td>
        </tr>
      )}
    </>
  )
}
