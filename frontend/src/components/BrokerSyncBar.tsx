import { useTrading212Status, useTrading212Sync } from '../api/hooks'
import type { Trading212Status } from '../api/types'
import { ACCOUNT_LABEL, lastSynced } from '../lib/broker'
import { formatLondonTime, timeAgo } from '../lib/format'

/** When holdings last came from Trading 212, any sync error, and a button to sync now. Hidden until T212 is set up. */
export function BrokerSyncBar() {
  const { data } = useTrading212Status()
  const sync = useTrading212Sync()
  if (!data?.configured) return null
  const synced = lastSynced(data)
  const errors = data.accounts.filter((a) => a.lastError)
  return (
    <div className="sync-bar" aria-live="polite">
      <span className="sync-source">Trading 212 · {accountNames(data)}</span>
      <span className="muted">
        {data.running ? (
          'Syncing…'
        ) : synced ? (
          <>
            synced <time dateTime={synced} title={formatLondonTime(synced)}>{timeAgo(synced)} ago</time>
          </>
        ) : (
          'not synced yet'
        )}
      </span>
      {errors.map((a) => (
        <span key={a.account} className="sync-error" role="alert">
          {ACCOUNT_LABEL[a.account]}: last sync failed ({a.lastError})
        </span>
      ))}
      <button
        type="button"
        className="button-quiet"
        onClick={() => sync.mutate()}
        disabled={data.running || sync.isPending}
      >
        Sync now
      </button>
    </div>
  )
}

function accountNames(status: Trading212Status): string {
  return status.accounts.map((a) => ACCOUNT_LABEL[a.account]).join(' + ')
}
