import { useState, type FormEvent } from 'react'
import {
  useBlockedPublishers,
  useBlockPublisher,
  useIngestStatus,
  useRunProvider,
  useStorage,
  useUnblockPublisher,
} from '../api/hooks'
import type { ProviderInfo } from '../api/types'
import { formatLondonTime, timeAgo } from '../lib/format'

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
        <p>News and filings sources, what is stored, and blocked publishers.</p>
      </header>
      <Providers />
      <Problems />
      <div className="status-columns">
        <StorageSection />
        <Blocklist />
      </div>
    </div>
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
            <th scope="col" className="num group-start">Companies</th>
            <th scope="col" className="num">Fetched</th>
            <th scope="col" className="num">New</th>
            <th scope="col" className="num">Duplicates</th>
            <th scope="col" className="num">Not relevant</th>
            <th scope="col" className="num">Blocked</th>
            <th scope="col" className="num">Failed</th>
            <th scope="col">
              <span className="visually-hidden">Actions</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {status.data.providers.map((p) => {
            const r = p.lastRun
            const state = !p.enabled
              ? 'Off (not configured)'
              : p.pausedUntil
                ? `Paused until ${formatLondonTime(p.pausedUntil)} (rate limited)`
                : r && r.failures > 0
                  ? 'Errors'
                  : r
                    ? 'OK'
                    : 'Waiting for first run'
            const key = state.split(' ')[0].toLowerCase()
            return (
              <tr key={p.name} data-state={key}>
                <td className="source-name">{p.name}</td>
                <td className="muted">{KIND_LABEL[p.kind]}</td>
                <td>
                  <span className="state-pill" data-state={key}>
                    {state}
                  </span>
                </td>
                <td className="num muted">
                  {r ? (
                    <time dateTime={r.finishedAt} title={formatLondonTime(r.finishedAt)}>
                      {timeAgo(r.finishedAt)} ago
                    </time>
                  ) : (
                    '–'
                  )}
                </td>
                <Count value={r?.targets} first />
                <Count value={r?.fetched} />
                <Count value={r?.created} highlight />
                <Count value={r?.duplicates} />
                <Count value={r?.irrelevant} />
                <Count value={r?.blocked} />
                <td className={`num${r && r.failures > 0 ? ' down' : ' count'}`}>{r?.failures ?? '–'}</td>
                <td>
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
function Count({ value, first = false, highlight = false }: { value?: number; first?: boolean; highlight?: boolean }) {
  const classes = ['num', 'count']
  if (first) classes.push('group-start')
  if (highlight && value) classes.push('count-new')
  if (value === 0) classes.push('count-zero')
  return <td className={classes.join(' ')}>{value ?? '–'}</td>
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
        <div className="table-wrap">
          <table className="problems data-table">
            <thead>
              <tr>
                <th scope="col">Source</th>
                <th scope="col">Company</th>
                <th scope="col">Error</th>
                <th scope="col" className="num">Last tried</th>
                <th scope="col" className="num">Last worked</th>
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
