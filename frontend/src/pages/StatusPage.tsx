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
    <div className="status-page">
      <h1>Status</h1>
      <Providers />
      <Problems />
      <StorageSection />
      <Blocklist />
    </div>
  )
}

function Providers() {
  const status = useIngestStatus()
  const run = useRunProvider()
  if (status.isPending) return <p>Loading…</p>
  if (status.isError) return <p className="error">Could not load source status.</p>
  return (
    <section>
      <h2>Sources</h2>
      <table className="providers">
        <thead>
          <tr>
            <th>Source</th>
            <th>Type</th>
            <th>State</th>
            <th>Last run</th>
            <th>Companies</th>
            <th>Fetched</th>
            <th>New</th>
            <th>Duplicates</th>
            <th>Not relevant</th>
            <th>Blocked</th>
            <th>Failed</th>
            <th />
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
            return (
              <tr key={p.name} data-state={state.split(' ')[0].toLowerCase()}>
                <td>{p.name}</td>
                <td>{KIND_LABEL[p.kind]}</td>
                <td>{state}</td>
                <td>{r ? <time dateTime={r.finishedAt} title={formatLondonTime(r.finishedAt)}>{timeAgo(r.finishedAt)} ago</time> : '–'}</td>
                <td>{r?.targets ?? '–'}</td>
                <td>{r?.fetched ?? '–'}</td>
                <td>{r?.created ?? '–'}</td>
                <td>{r?.duplicates ?? '–'}</td>
                <td>{r?.irrelevant ?? '–'}</td>
                <td>{r?.blocked ?? '–'}</td>
                <td className={r && r.failures > 0 ? 'down' : undefined}>{r?.failures ?? '–'}</td>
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
      <p className="muted">Runs since the app last started. “Run now” also lifts a rate-limit pause.</p>
    </section>
  )
}

function Problems() {
  const status = useIngestStatus()
  const errors = status.data?.cursors.filter((c) => c.lastError) ?? []
  return (
    <section>
      <h2>Problems</h2>
      {errors.length === 0 ? (
        <p>No source is currently failing.</p>
      ) : (
        <table className="problems">
          <thead>
            <tr>
              <th>Source</th>
              <th>Company</th>
              <th>Error</th>
              <th>Last tried</th>
              <th>Last worked</th>
            </tr>
          </thead>
          <tbody>
            {errors.map((c) => (
              <tr key={`${c.provider}-${c.symbol ?? 'all'}`}>
                <td>{c.provider}</td>
                <td>{c.symbol ?? 'All'}</td>
                <td>{c.lastError}</td>
                <td>{c.lastFetchedAt ? formatLondonTime(c.lastFetchedAt) : '–'}</td>
                <td>{c.lastSuccessAt ? formatLondonTime(c.lastSuccessAt) : 'never'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}

function StorageSection() {
  const storage = useStorage()
  if (!storage.data) return null
  const s = storage.data
  return (
    <section>
      <h2>Stored data</h2>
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
    <section>
      <h2>Blocked publishers</h2>
      <p className="muted">
        Articles from these publishers are not stored, and ones already stored are hidden. Names must match the
        publisher shown in the feed (capitals don’t matter).
      </p>
      <ul className="blocked-publishers">
        {list.data?.map((b) => (
          <li key={b.id}>
            {b.name}{' '}
            <button type="button" onClick={() => unblock.mutate(b.id)} disabled={unblock.isPending}>
              Unblock
            </button>
          </li>
        ))}
      </ul>
      <form onSubmit={submit}>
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
        {block.isError && <span className="error"> {block.error.message}</span>}
      </form>
    </section>
  )
}
