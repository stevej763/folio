import { useSearchParams } from 'react-router'
import { useIngestStatus, useRunProvider } from '../../api/hooks'
import type { ProviderCursor, ProviderInfo } from '../../api/types'
import { ago, formatLondonTime } from '../../lib/format'
import { providerState, resumesAt, type ProviderStateKey } from '../../lib/health'
import { PHONE, useMediaQuery } from '../../hooks/useMediaQuery'
import { CardTitle, StatePill } from './shared'

const KIND_LABEL: Record<ProviderInfo['kind'], string> = {
  COMPANY_NEWS: 'News (per company)',
  FEED_NEWS: 'News (general feeds)',
  FILINGS: 'Filings',
}

/** The count columns that Show all counts adds. */
const EXTRA_COUNTS = [
  { label: 'Companies', pick: (r: NonNullable<ProviderInfo['lastRun']>) => r.targets, before: 'new' },
  { label: 'Fetched', pick: (r: NonNullable<ProviderInfo['lastRun']>) => r.fetched, before: 'new' },
  { label: 'Duplicates', pick: (r: NonNullable<ProviderInfo['lastRun']>) => r.duplicates, before: 'failed' },
  { label: 'Not relevant', pick: (r: NonNullable<ProviderInfo['lastRun']>) => r.irrelevant, before: 'failed' },
  { label: 'Blocked', pick: (r: NonNullable<ProviderInfo['lastRun']>) => r.blocked, before: 'failed' },
] as const

/** News and filings sources: enabled ones, errors first, with the companies that are failing under the table. */
export function SourcesCard() {
  const status = useIngestStatus()
  const run = useRunProvider()
  const phone = useMediaQuery(PHONE)
  const [params, setParams] = useSearchParams()
  const allCounts = params.get('counts') === 'all'
  if (status.isPending) return <p className="state state-loading">Loading…</p>
  if (status.isError) return <p className="state state-error">Could not load source status.</p>

  const all = status.data.providers.map((p) => ({ p, state: providerState(p) }))
  const enabled = all.filter((x) => x.state.key !== 'off')
  const rows = [...enabled.filter((x) => x.state.key === 'errors'), ...enabled.filter((x) => x.state.key !== 'errors')]
  const off = all.filter((x) => x.state.key === 'off').map((x) => x.p.name)
  const errors = rows.filter((x) => x.state.key === 'errors').length
  const limited = rows.filter((x) => x.state.key === 'limited').length
  const failing = status.data.cursors.filter((c) => c.lastError)

  function toggleCounts() {
    setParams(
      (prev) => {
        const next = new URLSearchParams(prev)
        if (allCounts) next.delete('counts')
        else next.set('counts', 'all')
        return next
      },
      { replace: true },
    )
  }

  return (
    <section className="panel status-card status-wide" id="sources" aria-labelledby="sources-heading">
      <CardTitle
        id="sources-heading"
        name="Sources"
        pills={
          <>
            {errors > 0 && (
              <StatePill state="errors">
                {errors} error{errors === 1 ? '' : 's'}
              </StatePill>
            )}
            {limited > 0 && <StatePill state="limited">{limited} rate limited</StatePill>}
            {errors === 0 && limited === 0 && rows.length > 0 && <StatePill state="ok">OK</StatePill>}
          </>
        }
        meta="News and filings, since the app started"
      />
      {phone ? (
        <ul className="source-list">
          {rows.map(({ p, state }) => (
            <SourceItem key={p.name} p={p} state={state} failing={failing.filter((c) => c.provider === p.name)} />
          ))}
        </ul>
      ) : (
        <div className="table-wrap">
          <table className="providers data-table">
            <thead>
              <tr>
                <th scope="col">Source</th>
                <th scope="col">Type</th>
                <th scope="col">State</th>
                <th scope="col" className="num">
                  Last run
                </th>
                {allCounts &&
                  EXTRA_COUNTS.filter((c) => c.before === 'new').map((c) => (
                    <th key={c.label} scope="col" className="num">
                      {c.label}
                    </th>
                  ))}
                <th scope="col" className="num">
                  New
                </th>
                {allCounts &&
                  EXTRA_COUNTS.filter((c) => c.before === 'failed').map((c) => (
                    <th key={c.label} scope="col" className="num">
                      {c.label}
                    </th>
                  ))}
                <th scope="col" className="num">
                  Failed
                </th>
                <th scope="col">
                  <span className="visually-hidden">Actions</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {rows.map(({ p, state }) => {
                const r = p.lastRun
                return (
                  <tr key={p.name} data-state={state.key}>
                    <th scope="row" className="source-name">
                      {p.name}
                    </th>
                    <td className="muted">{KIND_LABEL[p.kind]}</td>
                    <td>
                      <StatePill state={state.key}>{state.label}</StatePill>
                    </td>
                    <td className="num muted">
                      {state.key === 'limited' ? (
                        `resumes ${resumesAt(p)}`
                      ) : r ? (
                        <time dateTime={r.finishedAt} title={formatLondonTime(r.finishedAt)}>
                          {ago(r.finishedAt)}
                        </time>
                      ) : (
                        '–'
                      )}
                    </td>
                    {allCounts &&
                      EXTRA_COUNTS.filter((c) => c.before === 'new').map((c) => (
                        <Count key={c.label} value={r && c.pick(r)} />
                      ))}
                    <td className={`num count${r && r.created > 0 ? ' count-new' : ''}`}>{r?.created ?? '–'}</td>
                    {allCounts &&
                      EXTRA_COUNTS.filter((c) => c.before === 'failed').map((c) => (
                        <Count key={c.label} value={r && c.pick(r)} />
                      ))}
                    <td className={`num count${r && r.failures > 0 ? ' count-failed' : ''}`}>{r?.failures ?? '–'}</td>
                    <td className="cell-run">
                      <button type="button" disabled={run.isPending} onClick={() => run.mutate(p.name)}>
                        Run now
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
      {[...new Set(failing.map((c) => c.provider))].map((name) => (
        <FailingCompanies key={name} provider={name} cursors={failing.filter((c) => c.provider === name)} />
      ))}
      <p className="card-footer">
        {off.length > 0 && (
          <span>
            {off.length} {off.length === 1 ? 'source is' : 'sources are'} off: {off.join(', ')}.
          </span>
        )}
        {!phone && (
          <button type="button" className="button-quiet" onClick={toggleCounts}>
            {allCounts ? 'Show fewer counts' : 'Show all counts'}
          </button>
        )}
      </p>
    </section>
  )
}

function Count({ value }: { value: number | undefined | null }) {
  return <td className={`num count${value === 0 ? ' count-zero' : ''}`}>{value ?? '–'}</td>
}

/** One source on a phone: a 44 px row, with the failing companies as a second line. */
function SourceItem({
  p,
  state,
  failing,
}: {
  p: ProviderInfo
  state: { key: ProviderStateKey; label: string }
  failing: ProviderCursor[]
}) {
  const r = p.lastRun
  const detail =
    state.key === 'limited'
      ? `resumes ${resumesAt(p)}`
      : r
        ? `${ago(r.finishedAt).replace(' ago', '')} · ${r.created} new`
        : '–'
  return (
    <li data-state={state.key}>
      <div className="source-item">
        <span className="source-name">{p.name}</span>
        <span className="muted">{detail}</span>
        <StatePill state={state.key}>{state.label}</StatePill>
      </div>
      {state.key === 'errors' && failing.length > 0 && (
        <p className="source-item-error">
          {failing.length} {failing.length === 1 ? 'company' : 'companies'}: {failing[0]!.lastError}
        </p>
      )}
    </li>
  )
}

/** The companies one source is failing on, as a box under the table. */
function FailingCompanies({ provider, cursors }: { provider: string; cursors: ProviderCursor[] }) {
  return (
    <div className="failing-box">
      <h3>
        {provider}: {cursors.length} {cursors.length === 1 ? 'company' : 'companies'} failing
      </h3>
      <div className="table-wrap">
        <table className="problems data-table">
          <thead>
            <tr>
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
            {cursors.map((c) => (
              <tr key={`${c.provider}-${c.symbol ?? 'all'}`}>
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
  )
}
