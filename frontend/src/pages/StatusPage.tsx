import { Fragment, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import {
  useBankHolidays,
  useBlockedPublishers,
  useBlockPublisher,
  useEmailSettings,
  useIngestStatus,
  useRunProvider,
  useStorage,
  useSummaryStatus,
  useTriageStatus,
  useSnapshotStatus,
  useSyncBankHolidays,
  useTrading212Status,
  useTrading212Sync,
  useUnblockPublisher,
} from '../api/hooks'
import type { ProviderInfo } from '../api/types'
import { ACCOUNT_LABEL } from '../lib/broker'
import { formatDate, formatLondonTime, formatMoney, timeAgo } from '../lib/format'
import { ROUNDUPS } from '../lib/emails'
import { anyEmailFailing, emailState, providerState } from '../lib/health'

const KIND_LABEL: Record<ProviderInfo['kind'], string> = {
  COMPANY_NEWS: 'News (per company)',
  FEED_NEWS: 'News (general feeds)',
  FILINGS: 'Filings',
}

/** Health of the news and filings sources, what is stored, and the publisher blocklist. */
export function StatusPage() {
  return (
    <div className="page status-page">
      <header className="page-header">
        <h1>Status</h1>
        <p>Broker sync, the emails, news and filings sources, what is stored, and blocked publishers.</p>
      </header>
      <Broker />
      <Emails />
      <Providers />
      <Problems />
      <Summaries />
      <Triage />
      <div className="status-columns">
        <StorageSection />
        <Blocklist />
      </div>
    </div>
  )
}

/** Trading 212: each account's last sync and figures, and holdings that couldn't be matched. */
function Broker() {
  const { data } = useTrading212Status()
  const sync = useTrading212Sync()
  if (!data?.accounts) return null
  return (
    <section className="panel" aria-labelledby="broker-heading">
      <h2 id="broker-heading" className="panel-title">
        Trading 212
      </h2>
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
                  <th scope="col" className="num">
                    Invested
                  </th>
                  <th scope="col" className="num">
                    Cash
                  </th>
                  <th scope="col" className="num">
                    Total
                  </th>
                  <th scope="col">History</th>
                  <th scope="col">Error</th>
                </tr>
              </thead>
              <tbody>
                {data.accounts.map((a) => {
                  const errors = [
                    a.lastError,
                    a.orders.lastError && `Orders: ${a.orders.lastError}`,
                    a.dividends.lastError && `Dividends: ${a.dividends.lastError}`,
                    a.transactions.lastError && `Deposits: ${a.transactions.lastError}`,
                  ].filter(Boolean)
                  const state = data.running
                    ? 'Syncing'
                    : errors.length > 0
                      ? 'Errors'
                      : a.lastSyncedAt
                        ? 'OK'
                        : 'Waiting'
                  const f = a.figures
                  return (
                    <tr key={a.account}>
                      <td className="source-name">{ACCOUNT_LABEL[a.account]}</td>
                      <td className="cell-state">
                        <span className="state-pill" data-state={state.toLowerCase()}>
                          {state}
                        </span>
                      </td>
                      <td className="muted" data-label="Last synced">
                        {a.lastSyncedAt ? (
                          <time dateTime={a.lastSyncedAt} title={formatLondonTime(a.lastSyncedAt)}>
                            {timeAgo(a.lastSyncedAt)} ago
                          </time>
                        ) : (
                          'never'
                        )}
                      </td>
                      <td className="num" data-label="Positions">
                        {a.positions}
                      </td>
                      <td className="num" data-label="Invested">
                        {f ? formatMoney(f.investedValue, f.currency) : '–'}
                      </td>
                      <td className="num" data-label="Cash">
                        {f ? formatMoney(f.cashAvailable, f.currency) : '–'}
                      </td>
                      <td className="num" data-label="Total">
                        {f ? formatMoney(f.totalValue, f.currency) : '–'}
                      </td>
                      <td className="muted cell-wide" data-label="History">
                        {a.orders.count} orders, {a.dividends.count} dividends
                        {`, ${a.transactions.count} cash movements`}
                      </td>
                      <td className="cell-error cell-wide">
                        {errors.map((e) => (
                          <div key={e}>{e}</div>
                        ))}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          {data.unmapped.length > 0 && (
            <div className="broker-unmapped">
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
            </div>
          )}
          <p className="panel-note">
            <button type="button" onClick={() => sync.mutate()} disabled={data.running || sync.isPending}>
              Sync now
            </button>{' '}
            Holdings sync every 15 minutes in UK business hours and every 2 hours outside them; orders, dividends,
            deposits and withdrawals hourly. Owned holdings, their shares and average price come from Trading 212.
          </p>
          <SnapshotNote />
        </>
      )}
    </section>
  )
}

const DAY = new Intl.DateTimeFormat('en-GB', { weekday: 'short', day: 'numeric', month: 'short', timeZone: 'UTC' })
const day = (iso: string) => DAY.format(new Date(`${iso}T00:00:00Z`))

/** The emails: whether the last send of each worked, and the bank holidays the daily one skips. */
function Emails() {
  const { data } = useEmailSettings()
  if (!data) return null
  const { key, label } = emailState(data)
  return (
    <section className="panel" aria-labelledby="email-heading">
      <h2 id="email-heading" className="panel-title">
        Emails
      </h2>
      <dl className="storage email-status">
        <dt>Daily update</dt>
        <dd>
          <span className="state-pill" data-state={key}>
            {label}
          </span>
        </dd>
        {data.enabled && data.mailConfigured && (
          <>
            <dt>Schedule</dt>
            <dd>
              Weekdays at {data.sendTime} to {data.recipient}, except bank holidays
            </dd>
            <dt>Last sent</dt>
            <dd>{data.lastSentOn ? day(data.lastSentOn) : 'never'}</dd>
          </>
        )}
        {data.lastError && (
          <>
            <dt>Last error</dt>
            <dd className="cell-error">
              {data.lastError}
              {data.lastAttemptAt && <span className="muted"> ({formatLondonTime(data.lastAttemptAt)})</span>}
            </dd>
          </>
        )}
        {ROUNDUPS.map(({ kind, label, when }) => {
          const r = data.roundups?.find((x) => x.kind === kind)
          if (!r) return null
          const state = emailState(data, r)
          return (
            <Fragment key={kind}>
              <dt>{label}</dt>
              <dd>
                <span className="state-pill" data-state={state.key}>
                  {state.label}
                </span>
                {r.enabled && data.mailConfigured && (
                  <span className="muted">
                    {' '}
                    {when}; last sent {r.lastSentOn ? day(r.lastSentOn) : 'never'}
                  </span>
                )}
                {r.lastError && (
                  <div className="cell-error">
                    {r.lastError}
                    {r.lastAttemptAt && <span className="muted"> ({formatLondonTime(r.lastAttemptAt)})</span>}
                  </div>
                )}
              </dd>
            </Fragment>
          )
        })}
      </dl>
      <BankHolidays />
      <p className="panel-note">
        Change the recipient and send time, switch the round-ups on, preview them or send a test in{' '}
        <Link to="/account#email">Account</Link>.
        {anyEmailFailing(data) && ' A failed send is tried again every 15 minutes for 4 hours after the send time.'}
      </p>
    </section>
  )
}

function BankHolidays() {
  const { data } = useBankHolidays()
  const sync = useSyncBankHolidays()
  if (!data) return null
  const error = data.lastSync?.error
  return (
    <p className="panel-note">
      Bank holidays (England and Wales, from GOV.UK):{' '}
      {data.known === 0 ? (
        'none known yet, so only weekends are skipped.'
      ) : (
        <>
          {data.next ? `next is ${data.next.title}, ${day(data.next.day)}` : 'none coming up'}; known until{' '}
          {formatDate(data.knownUntil!)}.
        </>
      )}
      {data.lastSync && !error && (
        <>
          {' '}
          Synced <time dateTime={data.lastSync.at}>{timeAgo(data.lastSync.at)} ago</time>.
        </>
      )}
      {error && <span className="state-error"> The last sync failed: {error}</span>}{' '}
      <button type="button" className="button-quiet" onClick={() => sync.mutate()} disabled={sync.isPending}>
        {sync.isPending ? 'Syncing…' : 'Sync bank holidays'}
      </button>
    </p>
  )
}

function Providers() {
  const status = useIngestStatus()
  const run = useRunProvider()
  if (status.isPending) return <p className="state state-loading">Loading…</p>
  if (status.isError) return <p className="state state-error">Could not load source status.</p>
  return (
    <section className="panel" aria-labelledby="sources-heading">
      <h2 id="sources-heading" className="panel-title">
        Sources
      </h2>
      <div className="table-wrap">
        <table className="providers data-table">
          <thead>
            <tr className="group-row">
              <th colSpan={4} />
              <th colSpan={7} className="group-start label">
                Counts from the last run
              </th>
              <th />
            </tr>
            <tr>
              <th scope="col">Source</th>
              <th scope="col">Type</th>
              <th scope="col">State</th>
              <th scope="col">Last run</th>
              <th scope="col" className="num group-start">
                Companies
              </th>
              <th scope="col" className="num">
                Fetched
              </th>
              <th scope="col" className="num">
                New
              </th>
              <th scope="col" className="num">
                Duplicates
              </th>
              <th scope="col" className="num">
                Not relevant
              </th>
              <th scope="col" className="num">
                Blocked
              </th>
              <th scope="col" className="num">
                Failed
              </th>
              <th scope="col">
                <span className="visually-hidden">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {status.data.providers.map((p) => {
              const r = p.lastRun
              const { key, label: state } = providerState(p)
              return (
                <tr key={p.name} data-state={key}>
                  <td className="source-name">{p.name}</td>
                  <td className="muted cell-kind">{KIND_LABEL[p.kind]}</td>
                  <td className="cell-state">
                    <span className="state-pill" data-state={key}>
                      {state}
                    </span>
                  </td>
                  <td className="num muted cell-last-run" data-label="Last run">
                    {r ? (
                      <time dateTime={r.finishedAt} title={formatLondonTime(r.finishedAt)}>
                        {timeAgo(r.finishedAt)} ago
                      </time>
                    ) : (
                      '–'
                    )}
                  </td>
                  <Count label="Companies" value={r?.targets} first />
                  <Count label="Fetched" value={r?.fetched} />
                  <Count label="New" value={r?.created} highlight />
                  <Count label="Duplicates" value={r?.duplicates} />
                  <Count label="Not relevant" value={r?.irrelevant} />
                  <Count label="Blocked" value={r?.blocked} />
                  <td className={`num${r && r.failures > 0 ? ' down' : ' count'}`} data-label="Failed">
                    {r?.failures ?? '–'}
                  </td>
                  <td className="cell-run">
                    <button type="button" disabled={!p.enabled || run.isPending} onClick={() => run.mutate(p.name)}>
                      Run now
                    </button>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <p className="panel-note">Runs since the app last started. “Run now” also lifts a rate-limit pause.</p>
    </section>
  )
}

/** A count from the last run: quiet unless it's the number of new items. */
function Count({
  label,
  value,
  first = false,
  highlight = false,
}: {
  label: string
  value?: number
  first?: boolean
  highlight?: boolean
}) {
  const classes = ['num', 'count']
  if (first) classes.push('group-start')
  if (highlight && value) classes.push('count-new')
  if (value === 0) classes.push('count-zero')
  return (
    <td className={classes.join(' ')} data-label={label}>
      {value ?? '–'}
    </td>
  )
}

function Problems() {
  const status = useIngestStatus()
  const errors = status.data?.cursors.filter((c) => c.lastError) ?? []
  return (
    <section className="panel" aria-labelledby="problems-heading">
      <h2 id="problems-heading" className="panel-title">
        Problems
      </h2>
      {errors.length === 0 ? (
        <p className="all-clear">No source is currently failing.</p>
      ) : (
        <div className="table-scroll">
          <div className="table-wrap">
            <table className="problems data-table">
              <thead>
                <tr>
                  <th scope="col">Source</th>
                  <th scope="col">Company</th>
                  <th scope="col">Error</th>
                  <th scope="col" className="num">
                    Last tried
                  </th>
                  <th scope="col" className="num">
                    Last worked
                  </th>
                </tr>
              </thead>
              <tbody>
                {errors.map((c) => (
                  <tr key={`${c.provider}-${c.symbol ?? 'all'}`}>
                    <td className="symbol">{c.provider}</td>
                    <td className="symbol">{c.symbol ?? 'All'}</td>
                    <td className="cell-error">{c.lastError}</td>
                    <td className="num muted">{c.lastFetchedAt ? formatLondonTime(c.lastFetchedAt) : '–'}</td>
                    <td className="num muted">{c.lastSuccessAt ? formatLondonTime(c.lastSuccessAt) : 'never'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </section>
  )
}

/** Why an AI block is off, and where to change that. */
function AiOff({ configured }: { configured: boolean }) {
  return (
    <p className="muted">
      {configured ? (
        <>
          Off. Switch it on in <Link to="/account#ai">Account</Link>.
        </>
      ) : (
        <>
          Off. Add <code>ANTHROPIC_API_KEY</code> to <code>.env</code> and restart, then switch it on in{' '}
          <Link to="/account#ai">Account</Link>.
        </>
      )}
    </p>
  )
}

/** AI summaries of RNS filings: the queue, today's use against its caps, and anything wrong. */
function Summaries() {
  const { data: s } = useSummaryStatus()
  if (!s) return null
  return (
    <section className="panel" aria-labelledby="summaries-heading">
      <h2 id="summaries-heading" className="panel-title">
        Summaries
      </h2>
      {!s.enabled || !s.configured ? (
        <AiOff configured={s.configured} />
      ) : (
        <>
          {s.pausedUntil && (
            <p className="state-error">
              Paused until {formatLondonTime(s.pausedUntil)}: the Claude API account is out of credit.
            </p>
          )}
          <dl className="storage">
            <dt>Filings</dt>
            <dd>
              {s.done} summarised, {s.pending} waiting, {s.skipped} skipped, {s.failed} failed
            </dd>
            <dt>Today</dt>
            <dd>
              {s.today.filings} of {s.today.filingCap} filings,{' '}
              {(s.today.inputTokens + s.today.outputTokens).toLocaleString('en-GB')} of{' '}
              {s.today.tokenCap.toLocaleString('en-GB')} tokens
            </dd>
            <dt>Cost today</dt>
            <dd>About ${s.today.estimatedCostUsd.toFixed(4)}</dd>
            <dt>Model</dt>
            <dd>{s.model}</dd>
            {s.lastError && (
              <>
                <dt>Last error</dt>
                <dd className="state-error">{s.lastError}</dd>
              </>
            )}
          </dl>
        </>
      )}
    </section>
  )
}

/** AI relevance and story grouping of news: the queue, today's use against its cap, and anything wrong. */
function Triage() {
  const { data: s } = useTriageStatus()
  if (!s) return null
  return (
    <section className="panel" aria-labelledby="triage-heading">
      <h2 id="triage-heading" className="panel-title">
        News triage
      </h2>
      {!s.enabled || !s.configured ? (
        <AiOff configured={s.configured} />
      ) : (
        <>
          {s.pausedUntil && (
            <p className="state-error">
              Paused until {formatLondonTime(s.pausedUntil)}: the Claude API account is out of credit.
            </p>
          )}
          <dl className="storage">
            <dt>Waiting</dt>
            <dd>{s.pending.toLocaleString('en-GB')}</dd>
            <dt>Today</dt>
            <dd>
              {s.today.articles.toLocaleString('en-GB')} articles in {s.today.calls.toLocaleString('en-GB')} requests,{' '}
              {(s.today.inputTokens + s.today.outputTokens).toLocaleString('en-GB')} of{' '}
              {s.today.tokenCap.toLocaleString('en-GB')} tokens
            </dd>
            <dt>Cost today</dt>
            <dd>About ${s.today.estimatedCostUsd.toFixed(4)}</dd>
            <dt>Model</dt>
            <dd>{s.model}</dd>
            {s.lastError && (
              <>
                <dt>Last error</dt>
                <dd className="state-error">{s.lastError}</dd>
              </>
            )}
          </dl>
        </>
      )}
    </section>
  )
}

function StorageSection() {
  const storage = useStorage()
  if (!storage.data) return null
  const s = storage.data
  return (
    <section className="panel" aria-labelledby="storage-heading">
      <h2 id="storage-heading" className="panel-title">
        Stored data
      </h2>
      <dl className="storage">
        <dt>Articles</dt>
        <dd>
          {s.articles.toLocaleString('en-GB')} ({s.keptArticles.toLocaleString('en-GB')} kept)
        </dd>
        <dt>Filings</dt>
        <dd>{s.filings.toLocaleString('en-GB')}</dd>
        <dt>Oldest article</dt>
        <dd>{s.oldestArticle ? formatLondonTime(s.oldestArticle) : '–'}</dd>
        <dt>Clean-up</dt>
        <dd>
          Nightly at 03:30, articles older than {s.retention.months} months (before{' '}
          {formatLondonTime(s.retention.cutoff)}) are deleted unless kept. Filings are not deleted.
          {s.retention.lastRun &&
            ` Last run ${formatLondonTime(s.retention.lastRun.at)}: ${s.retention.lastRun.deleted} deleted.`}
        </dd>
        <dt>Hidden by blocklist</dt>
        <dd>{s.blockedArticlesStored.toLocaleString('en-GB')} stored articles</dd>
      </dl>
    </section>
  )
}

function Blocklist() {
  const list = useBlockedPublishers()
  const block = useBlockPublisher()
  const unblock = useUnblockPublisher()
  const [name, setName] = useState('')

  async function submit(e: FormEvent) {
    e.preventDefault()
    await block.mutateAsync(name)
    setName('')
  }

  return (
    <section className="panel" aria-labelledby="blocked-heading">
      <h2 id="blocked-heading" className="panel-title">
        Blocked publishers
      </h2>
      <p className="muted">
        Articles from these publishers are not stored, and ones already stored are hidden. Names must match the
        publisher shown in the feed (capitals don’t matter).
      </p>
      <ul className="blocked-publishers">
        {list.data?.map((b) => (
          <li key={b.id}>
            {b.name}{' '}
            <button
              type="button"
              className="button-quiet"
              onClick={() => unblock.mutate(b.id)}
              disabled={unblock.isPending}
            >
              Unblock
            </button>
          </li>
        ))}
      </ul>
      <form onSubmit={submit} className="inline-form">
        <input
          aria-label="Publisher to block"
          placeholder="Publisher name, e.g. StockInvest.us"
          value={name}
          onChange={(e) => setName(e.target.value)}
          required
        />
        <button type="submit" disabled={block.isPending}>
          Block
        </button>
        {block.isError && (
          <span className="error" role="alert">
            {' '}
            {block.error.message}
          </span>
        )}
      </form>
    </section>
  )
}

/** When the nightly portfolio snapshot last ran, for the Performance page's history. */
function SnapshotNote() {
  const { data } = useSnapshotStatus()
  if (!data) return null
  const skipped = data.lastRun?.skipped ?? []
  return (
    <p className="panel-note">
      Portfolio history:{' '}
      {data.days === 0
        ? 'no snapshots yet'
        : `${data.days} day${data.days === 1 ? '' : 's'}, latest ${formatDate(data.latest!)}`}
      . A snapshot is saved each night just after midnight.
      {skipped.length > 0 && <span className="state-error"> Last run skipped {skipped.join('; ')}.</span>}
    </p>
  )
}
