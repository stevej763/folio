import { useTrading212Status, useTrading212Sync } from '../../api/hooks'
import { ACCOUNT_LABEL, accountState } from '../../lib/broker'
import { ago, formatLondonTime } from '../../lib/format'
import { worstState } from '../../lib/health'
import { CardTitle, StatePill } from './shared'

/** Trading 212: each account's state and last sync, and holdings that couldn't be matched. */
export function BrokerCard() {
  const { data } = useTrading212Status()
  const sync = useTrading212Sync()
  if (!data?.accounts) return null
  const states = data.accounts.map((a) => ({ a, ...accountState(data, a) }))
  const worst = worstState(states.map((s) => s.key))
  const label = states.find((s) => s.key === worst)?.label
  return (
    <section className="panel status-card" id="broker" aria-labelledby="broker-heading">
      <CardTitle
        id="broker-heading"
        name="Broker sync"
        pills={data.configured && label && <StatePill state={worst!}>{label}</StatePill>}
        meta="Trading 212"
      />
      {!data.configured ? (
        <p className="muted">
          Not set up. Add <code>T212_ISA_API_KEY</code> and <code>T212_ISA_API_SECRET</code> to <code>.env</code> and
          restart to sync your holdings.
        </p>
      ) : (
        <>
          <div className="table-wrap">
            <table className="broker data-table">
              <thead>
                <tr>
                  <th scope="col">Account</th>
                  <th scope="col">State</th>
                  <th scope="col">Last synced</th>
                  <th scope="col" className="num">
                    Positions
                  </th>
                </tr>
              </thead>
              <tbody>
                {states.map(({ a, key, label }) => (
                  <tr key={a.account}>
                    <th scope="row" className="source-name">
                      {ACCOUNT_LABEL[a.account]}
                    </th>
                    <td>
                      <StatePill state={key}>{label}</StatePill>
                    </td>
                    <td className="muted">
                      {a.lastSyncedAt ? (
                        <time dateTime={a.lastSyncedAt} title={formatLondonTime(a.lastSyncedAt)}>
                          {ago(a.lastSyncedAt)}
                        </time>
                      ) : (
                        'never'
                      )}
                    </td>
                    <td className="num">{a.positions}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {states.some((s) => s.errors.length > 0) && (
            <ul className="status-errors">
              {states.flatMap(({ a, errors }) =>
                errors.map((e) => (
                  <li key={`${a.account}-${e}`}>
                    {states.length > 1 ? `${ACCOUNT_LABEL[a.account]}: ` : ''}
                    {e}
                  </li>
                )),
              )}
            </ul>
          )}
          {data.unmapped.length > 0 && (
            <details className="broker-unmapped">
              <summary>
                {data.unmapped.length} {data.unmapped.length === 1 ? 'holding' : 'holdings'} not matched to a listing
              </summary>
              <p>
                Held in Trading 212 but not matched to a London or US listing, so not in your holdings (they still count
                in Trading 212's totals). Matching is retried on Sync now and every 6 hours:
              </p>
              <ul>
                {data.unmapped.map((u) => (
                  <li key={u.ticker}>
                    <span className="symbol">{u.ticker}</span> {u.name}
                    {u.isin && <span className="muted"> ({u.isin})</span>}
                  </li>
                ))}
              </ul>
            </details>
          )}
          <p className="card-footer">
            <button type="button" onClick={() => sync.mutate()} disabled={data.running || sync.isPending}>
              Sync now
            </button>
            <span>Every 15 min in UK business hours. Orders and dividends hourly.</span>
          </p>
        </>
      )}
    </section>
  )
}
