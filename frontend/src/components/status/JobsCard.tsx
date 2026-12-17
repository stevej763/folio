import { useBankHolidays, useSnapshotStatus, useStorage, useSyncBankHolidays } from '../../api/hooks'
import { ago, formatDate, formatLondonTime } from '../../lib/format'
import { worstState } from '../../lib/health'
import { CardTitle, StatePill } from './shared'

/** The jobs that run on their own: the nightly snapshot, the bank holiday sync and the article clean-up. */
export function JobsCard() {
  const snapshots = useSnapshotStatus().data
  const holidays = useBankHolidays().data
  const storage = useStorage().data
  const sync = useSyncBankHolidays()
  const skipped = snapshots?.lastRun?.skipped ?? []
  const holidayError = holidays?.lastSync?.error ?? null
  const states = [skipped.length > 0 ? 'paused' : 'ok', holidayError ? 'errors' : 'ok']
  const worst = worstState(states)
  return (
    <section className="panel status-card" id="jobs" aria-labelledby="jobs-heading">
      <CardTitle
        id="jobs-heading"
        name="Background jobs"
        pills={
          <StatePill state={worst ?? 'ok'}>
            {worst === 'errors' ? 'Errors' : worst === 'paused' ? 'Warning' : 'OK'}
          </StatePill>
        }
      />
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th scope="col">Job</th>
              <th scope="col">Runs</th>
              <th scope="col">Last run</th>
              <th scope="col">State</th>
            </tr>
          </thead>
          <tbody>
            {snapshots && (
              <tr>
                <th scope="row" className="source-name">
                  Portfolio snapshot
                </th>
                <td className="muted">Nightly, just after midnight</td>
                <td className="muted">
                  {snapshots.latest
                    ? `${formatDate(snapshots.latest)}, ${snapshots.days} ${snapshots.days === 1 ? 'day' : 'days'} kept`
                    : 'No snapshots yet'}
                </td>
                <td>
                  {skipped.length > 0 ? (
                    <>
                      <StatePill state="paused">Skipped</StatePill>
                      <div className="cell-note">Skipped {skipped.join('; ')}</div>
                    </>
                  ) : (
                    <StatePill state="ok">OK</StatePill>
                  )}
                </td>
              </tr>
            )}
            {holidays && (
              <tr>
                <th scope="row" className="source-name">
                  Bank holidays
                </th>
                <td className="muted">Daily, from GOV.UK</td>
                <td className="muted">
                  {holidays.lastSync ? (
                    <time dateTime={holidays.lastSync.at} title={formatLondonTime(holidays.lastSync.at)}>
                      {ago(holidays.lastSync.at)}
                    </time>
                  ) : (
                    'never'
                  )}{' '}
                  <button
                    type="button"
                    className="button-quiet"
                    onClick={() => sync.mutate()}
                    disabled={sync.isPending}
                    aria-label="Sync bank holidays now"
                  >
                    {sync.isPending ? 'Syncing…' : 'Sync'}
                  </button>
                </td>
                <td>
                  {holidayError ? (
                    <>
                      <StatePill state="errors">Errors</StatePill>
                      <div className="cell-error">{holidayError}</div>
                    </>
                  ) : (
                    <StatePill state="ok">OK</StatePill>
                  )}
                </td>
              </tr>
            )}
            {storage && (
              <tr>
                <th scope="row" className="source-name">
                  Article clean-up
                </th>
                <td className="muted">Nightly, 03:30</td>
                <td className="muted">
                  {storage.retention.lastRun
                    ? `${formatDate(storage.retention.lastRun.at)}, ${storage.retention.lastRun.deleted.toLocaleString('en-GB')} deleted`
                    : 'Not run since the app started'}
                </td>
                <td>
                  <StatePill state={storage.retention.lastRun ? 'ok' : 'waiting'}>
                    {storage.retention.lastRun ? 'OK' : 'Waiting'}
                  </StatePill>
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
      {storage && (
        <p className="card-note">
          Stored: {storage.articles.toLocaleString('en-GB')} articles ({storage.keptArticles.toLocaleString('en-GB')}{' '}
          kept), {storage.filings.toLocaleString('en-GB')} filings. Articles older than {storage.retention.months}{' '}
          months are deleted unless kept.
        </p>
      )}
    </section>
  )
}
