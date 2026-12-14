import { useTrading212Status, useTrading212Sync } from '../api/hooks'
import type { Trading212Status } from '../api/types'
import { ACCOUNT_LABEL, lastSynced } from '../lib/broker'
import { formatLondonTime, timeAgo } from '../lib/format'

interface Props {
  /**
   * inline (default): a line under the summary figures, with any sync errors. title: compact, for the
   * Holdings title bar, without errors (SyncErrors shows those under the figures).
   */
  variant?: 'inline' | 'title'
}

/** When holdings last came from Trading 212, and a button to sync now. Hidden until T212 is set up. */
export function BrokerSyncBar({ variant = 'inline' }: Props) {
  const { data } = useTrading212Status()
  const sync = useTrading212Sync()
  if (!data?.configured) return null
  const synced = lastSynced(data)
  return (
    <div className={`sync-bar${variant === 'title' ? ' sync-bar-title' : ''}`} aria-live="polite">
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
      {variant === 'inline' && <SyncErrorList status={data} />}
      <button
        type="button"
        className="button-quiet sync-now"
        onClick={() => sync.mutate()}
        disabled={data.running || sync.isPending}
      >
        Sync now
      </button>
    </div>
  )
}

/** Trading 212 accounts whose last sync failed, on their own (the title bar's sync status leaves them out). */
export function SyncErrors() {
  const { data } = useTrading212Status()
  if (!data?.configured || !data.accounts.some((a) => a.lastError)) return null
  return (
    <div className="sync-errors">
      <SyncErrorList status={data} />
    </div>
  )
}

function SyncErrorList({ status }: { status: Trading212Status }) {
  return status.accounts
    .filter((a) => a.lastError)
    .map((a) => (
      <span key={a.account} className="sync-error" role="alert">
        {ACCOUNT_LABEL[a.account]}: last sync failed ({a.lastError})
      </span>
    ))
}

function accountNames(status: Trading212Status): string {
  return status.accounts.map((a) => ACCOUNT_LABEL[a.account]).join(' + ')
}
