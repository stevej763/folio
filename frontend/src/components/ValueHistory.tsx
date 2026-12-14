import { useMemo, useState } from 'react'
import { CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { usePortfolioHistory, useTakeSnapshot } from '../api/hooks'
import type { HistoryPoint } from '../api/types'
import { changeClass, formatDate, formatMoney, formatPercent } from '../lib/format'
import {
  formatCompactGbp,
  formatDay,
  inRange,
  londonToday,
  RANGES,
  rangeStats,
  type HistoryRange,
} from '../lib/history'
import { signed } from '../lib/summary'

/** What the portfolio was worth each night, against what had been paid in. */
export function ValueHistory() {
  const history = usePortfolioHistory()
  const [range, setRange] = useState<HistoryRange>('3M')
  const today = londonToday()
  const points = useMemo(() => inRange(history.data ?? [], range, today), [history.data, range, today])
  const stats = rangeStats(points)

  return (
    <section className="panel" aria-labelledby="value-heading">
      <div className="panel-head">
        <h2 id="value-heading" className="panel-title">
          Value over time
        </h2>
        <div className="range-toggle" role="group" aria-label="Range">
          {RANGES.map((r) => (
            <button key={r.value} type="button" aria-pressed={range === r.value} onClick={() => setRange(r.value)}>
              {r.label}
            </button>
          ))}
        </div>
      </div>
      {history.isPending ? (
        <p className="state state-loading">Loading…</p>
      ) : history.isError ? (
        <p className="state state-error">Could not load history.</p>
      ) : history.data.length === 0 ? (
        <EmptyHistory />
      ) : (
        <>
          {stats && (
            <dl className="summary-figures">
              <div className="summary-figure summary-value">
                <dt>Value</dt>
                <dd className="num">{formatMoney(stats.latest.value, 'GBP')}</dd>
              </div>
              <div className="summary-figure">
                <dt>Change</dt>
                <dd className={`num ${changeClass(stats.change)}`}>
                  {signed(formatMoney(stats.change, 'GBP'), stats.change)}{' '}
                  <span className="summary-percent">{formatPercent(stats.changePercent)}</span>
                </dd>
              </div>
              {stats.growth !== null && (
                <div className="summary-figure">
                  <dt title="The change in value less what was paid in over the same days">Growth excl. deposits</dt>
                  <dd className={`num ${changeClass(stats.growth)}`}>
                    {signed(formatMoney(stats.growth, 'GBP'), stats.growth)}
                  </dd>
                </div>
              )}
              <div className="summary-figure">
                <dt>High</dt>
                <dd className="num">
                  {formatMoney(stats.high.value, 'GBP')}{' '}
                  <span className="summary-percent">{formatDay(stats.high.date)}</span>
                </dd>
              </div>
              <div className="summary-figure">
                <dt>Low</dt>
                <dd className="num">
                  {formatMoney(stats.low.value, 'GBP')}{' '}
                  <span className="summary-percent">{formatDay(stats.low.date)}</span>
                </dd>
              </div>
            </dl>
          )}
          {points.length === 0 ? (
            <p className="state state-empty">No snapshots in this range.</p>
          ) : (
            <HistoryChart points={points} />
          )}
          <p className="chart-note muted">
            One point a night, from Trading 212’s figures at midnight. History starts on{' '}
            {formatDate(history.data[0].date)}.
          </p>
          <HistoryTable points={points} />
        </>
      )}
    </section>
  )
}

function EmptyHistory() {
  const take = useTakeSnapshot()
  return (
    <div className="state state-empty">
      <p>No history yet. A snapshot of your Trading 212 value is saved each night just after midnight.</p>
      <button type="button" onClick={() => take.mutate()} disabled={take.isPending}>
        {take.isPending ? 'Taking snapshot…' : 'Take a snapshot now'}
      </button>
      {take.data && take.data.saved.length === 0 && (
        <p className="state-error">Nothing saved: {take.data.skipped.join('; ')}</p>
      )}
      {take.isError && <p className="state-error">Could not take a snapshot.</p>}
    </div>
  )
}

function HistoryChart({ points }: { points: HistoryPoint[] }) {
  const spansYears = points[0].date.slice(0, 4) !== points[points.length - 1].date.slice(0, 4)
  const hasContributed = points.some((p) => p.netContributed !== null)
  const single = points.length === 1
  return (
    <div className="chart" role="img" aria-label="Portfolio value over time">
      <ResponsiveContainer width="100%" height={300}>
        <ComposedChart data={points} margin={{ top: 8, right: 16, bottom: 0, left: 8 }}>
          <CartesianGrid stroke="var(--border)" strokeDasharray="0" vertical={false} />
          <XAxis
            dataKey="date"
            tickFormatter={(d: string) => formatDay(d, spansYears && points.length > 60)}
            tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
            stroke="var(--border-strong)"
            minTickGap={32}
          />
          <YAxis
            tickFormatter={formatCompactGbp}
            tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
            stroke="var(--border-strong)"
            width={64}
            domain={['auto', 'auto']}
          />
          <Tooltip content={<HistoryTooltip />} cursor={{ stroke: 'var(--border-strong)' }} />
          <Legend
            wrapperStyle={{ fontSize: 12, color: 'var(--text)' }}
            itemSorter={(item) => (item.dataKey === 'value' ? 0 : 1)}
          />
          <Line
            name="Value"
            dataKey="value"
            type="linear"
            stroke="var(--chart-value)"
            strokeWidth={2}
            dot={single ? { r: 4, fill: 'var(--chart-value)' } : false}
            activeDot={{ r: 4, stroke: 'var(--surface)', strokeWidth: 2 }}
            isAnimationActive={false}
            connectNulls
          />
          {hasContributed && (
            <Line
              name="Paid in"
              dataKey="netContributed"
              type="stepAfter"
              stroke="var(--text-muted)"
              strokeWidth={2}
              strokeDasharray="4 3"
              dot={false}
              activeDot={{ r: 4, stroke: 'var(--surface)', strokeWidth: 2 }}
              isAnimationActive={false}
              connectNulls
            />
          )}
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  )
}

interface TooltipProps {
  active?: boolean
  payload?: { payload: HistoryPoint }[]
}

function HistoryTooltip({ active, payload }: TooltipProps) {
  const p = active ? payload?.[0]?.payload : undefined
  if (!p) return null
  return (
    <div className="chart-tooltip">
      <div className="chart-tooltip-title">{formatDate(p.date)}</div>
      <dl>
        <dt>
          <span className="swatch swatch-value" />
          Value
        </dt>
        <dd className="num">{formatMoney(p.value, 'GBP')}</dd>
        {p.netContributed !== null && (
          <>
            <dt>
              <span className="swatch swatch-paid" />
              Paid in
            </dt>
            <dd className="num">{formatMoney(p.netContributed, 'GBP')}</dd>
          </>
        )}
        <dt>Cash</dt>
        <dd className="num">{formatMoney(p.cash, 'GBP')}</dd>
      </dl>
    </div>
  )
}

/** The same points as a table, for screen readers and exact figures. */
function HistoryTable({ points }: { points: HistoryPoint[] }) {
  return (
    <details className="chart-table">
      <summary>Show as table</summary>
      <div className="table-wrap">
        <table className="data-table">
          <thead>
            <tr>
              <th scope="col">Date</th>
              <th scope="col" className="num">
                Value
              </th>
              <th scope="col" className="num">
                Invested
              </th>
              <th scope="col" className="num">
                Cash
              </th>
              <th scope="col" className="num">
                Paid in
              </th>
            </tr>
          </thead>
          <tbody>
            {[...points].reverse().map((p) => (
              <tr key={p.date}>
                <td className="muted">{formatDate(p.date)}</td>
                <td className="num">{formatMoney(p.value, 'GBP')}</td>
                <td className="num">{formatMoney(p.investedValue, 'GBP')}</td>
                <td className="num">{formatMoney(p.cash, 'GBP')}</td>
                <td className="num">{formatMoney(p.netContributed, 'GBP')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  )
}
