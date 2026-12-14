import { useMemo, useState } from 'react'
import { Link } from 'react-router'
import { Area, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { useContributions, useDividendSummary, useTrading212Status } from '../api/hooks'
import { NumberInput } from './NumberInput'
import { useProjectionSettings } from '../hooks/useProjectionSettings'
import { sumFigure } from '../lib/broker'
import { formatMoney } from '../lib/format'
import { formatCompactGbp } from '../lib/history'
import { ISA_ALLOWANCE, projectMonteCarlo, projectScenarios, type ProjectionInputs } from '../lib/projection'

/** One row for the chart, whichever mode: a shaded band, a central line, and what was paid in. */
interface Row {
  year: number
  band: [number, number]
  low: number
  mid: number
  high: number
  contributed: number
}

/** Where the portfolio could get to, from today's value and what's paid in each month. */
export function ProjectionPanel() {
  const [settings, updateSettings] = useProjectionSettings()
  const broker = useTrading212Status().data
  const contributions = useContributions().data
  const dividends = useDividendSummary().data

  const startValue = broker?.configured ? (sumFigure(broker.accounts, (f) => f.totalValue)?.amount ?? null) : null
  const suggestedMonthly = Math.max(0, Math.round(contributions?.averageMonthly ?? 0))
  const trailingDividends = dividends?.find((d) => d.currency === 'GBP')?.last12Months ?? 0

  const [real, setReal] = useState<boolean | null>(null)
  const [reinvest, setReinvest] = useState<boolean | null>(null)

  // Years and the monthly amount are saved in this browser, so they survive a reload.
  const monthlyContribution = Math.max(0, settings.monthly ?? suggestedMonthly)
  const projectedYears = clamp(settings.years, 1, 60)
  const inToday = real ?? settings.real
  const reinvestDividends = reinvest ?? settings.reinvestDividends
  const dividendYield = startValue && startValue > 0 ? (trailingDividends / startValue) * 100 : 0
  const inputs = useMemo<ProjectionInputs | null>(
    () =>
      startValue === null
        ? null
        : {
            startValue,
            monthlyContribution,
            years: projectedYears,
            inflation: settings.inflation,
            real: inToday,
            reinvestDividends,
            dividendYield,
          },
    [startValue, monthlyContribution, projectedYears, settings.inflation, inToday, reinvestDividends, dividendYield],
  )

  const montecarlo = settings.mode === 'montecarlo'
  const rows = useMemo<Row[]>(() => {
    if (!inputs) return []
    if (montecarlo) {
      return projectMonteCarlo(inputs, {
        expected: settings.expected,
        volatility: settings.volatility,
        runs: clamp(settings.runs, 100, 10_000),
      }).map((p) => ({
        year: p.year,
        band: [p.p10, p.p90],
        low: p.p10,
        mid: p.p50,
        high: p.p90,
        contributed: p.contributed,
      }))
    }
    return projectScenarios(inputs, settings).map((p) => ({
      year: p.year,
      band: [p.low, p.high],
      low: p.low,
      mid: p.expected,
      high: p.high,
      contributed: p.contributed,
    }))
  }, [inputs, montecarlo, settings])

  const labels = montecarlo
    ? { band: '10th–90th percentile', mid: 'Median', low: '10th percentile', high: '90th percentile' }
    : {
        band: `${settings.low}–${settings.high}% a year`,
        mid: `${settings.expected}% a year`,
        low: `${settings.low}%`,
        high: `${settings.high}%`,
      }
  const end = rows[rows.length - 1]

  return (
    <section className="panel" aria-labelledby="projection-heading">
      <div className="panel-head">
        <h2 id="projection-heading" className="panel-title">
          Projection
        </h2>
        <p className="muted panel-aside">
          {montecarlo
            ? `Monte Carlo: ${settings.expected}% a year on average, ${settings.volatility}% volatility, ${settings.runs.toLocaleString('en-GB')} runs.`
            : `Scenarios: ${settings.low}%, ${settings.expected}% and ${settings.high}% a year.`}{' '}
          <Link to="/account#projection-heading">Change in settings</Link>
        </p>
      </div>
      {!inputs ? (
        <p className="state state-empty">Connect Trading 212 (see Status) to project your portfolio.</p>
      ) : (
        <>
          <div className="projection-inputs">
            <label className="field">
              Years
              <NumberInput
                min={1}
                max={60}
                step={1}
                value={projectedYears}
                onValue={(n) => updateSettings({ years: clamp(Math.round(n), 1, 60) })}
              />
            </label>
            <label className="field">
              Paid in each month (£)
              <NumberInput
                min={0}
                step={50}
                value={monthlyContribution}
                onValue={(n) => updateSettings({ monthly: Math.max(0, n) })}
              />
            </label>
            <label className="check">
              <input type="checkbox" checked={inputs.real} onChange={(e) => setReal(e.target.checked)} />
              In today’s money ({settings.inflation}% inflation)
            </label>
            <label className="check">
              <input
                type="checkbox"
                checked={inputs.reinvestDividends}
                onChange={(e) => setReinvest(e.target.checked)}
              />
              Reinvest dividends
              {!inputs.reinvestDividends && ` (yield ${inputs.dividendYield.toFixed(1)}% taken out)`}
            </label>
          </div>
          {settings.monthly === null
            ? contributions?.averageMonthly != null && (
                <p className="chart-note muted">Monthly amount defaults to your average over the last 12 months.</p>
              )
            : settings.monthly !== suggestedMonthly && (
                <p className="chart-note muted">
                  <button type="button" className="button-quiet" onClick={() => updateSettings({ monthly: null })}>
                    Use my 12-month average ({formatMoney(suggestedMonthly, 'GBP')})
                  </button>
                </p>
              )}
          {inputs.monthlyContribution * 12 > ISA_ALLOWANCE && (
            <p className="callout">
              £{(inputs.monthlyContribution * 12).toLocaleString('en-GB')} a year is over the £20,000 ISA allowance.
            </p>
          )}
          {end && (
            <dl className="summary-figures">
              <div className="summary-figure summary-value">
                <dt>
                  {montecarlo ? 'Median' : 'Expected'} in {end.year} years
                </dt>
                <dd className="num">{formatMoney(end.mid, 'GBP')}</dd>
              </div>
              <div className="summary-figure">
                <dt>Range</dt>
                <dd className="num">
                  {formatMoney(end.low, 'GBP')} – {formatMoney(end.high, 'GBP')}
                </dd>
              </div>
              <div className="summary-figure">
                <dt>Paid in, incl. today’s value</dt>
                <dd className="num">{formatMoney(end.contributed, 'GBP')}</dd>
              </div>
            </dl>
          )}
          <ProjectionChart rows={rows} labels={labels} />
          <p className="chart-note muted">
            {inputs.real ? 'In today’s money. ' : 'In future pounds. '}
            Contributions rise with inflation. Not a forecast: returns vary year to year and past performance is no
            guide.
          </p>
        </>
      )}
    </section>
  )
}

function ProjectionChart({ rows, labels }: { rows: Row[]; labels: Record<'band' | 'mid' | 'low' | 'high', string> }) {
  return (
    <div className="chart" role="img" aria-label="Projected portfolio value by year">
      <ResponsiveContainer width="100%" height={320}>
        <ComposedChart data={rows} margin={{ top: 8, right: 16, bottom: 0, left: 8 }}>
          <CartesianGrid stroke="var(--border)" vertical={false} />
          <XAxis
            dataKey="year"
            tickFormatter={(y: number) => (y === 0 ? 'Now' : `${y}y`)}
            tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
            stroke="var(--border-strong)"
            minTickGap={16}
          />
          <YAxis
            tickFormatter={formatCompactGbp}
            tick={{ fill: 'var(--text-muted)', fontSize: 11 }}
            stroke="var(--border-strong)"
            width={64}
          />
          <Tooltip content={<ProjectionTooltip labels={labels} />} cursor={{ stroke: 'var(--border-strong)' }} />
          <Legend wrapperStyle={{ fontSize: 12, color: 'var(--text)' }} />
          <Area
            name={labels.band}
            dataKey="band"
            stroke="none"
            fill="var(--chart-projection)"
            fillOpacity={0.16}
            legendType="square"
            isAnimationActive={false}
            activeDot={false}
          />
          <Line
            name={labels.mid}
            dataKey="mid"
            stroke="var(--chart-projection)"
            strokeWidth={2}
            dot={false}
            activeDot={{ r: 4, stroke: 'var(--surface)', strokeWidth: 2 }}
            isAnimationActive={false}
          />
          <Line
            name="Paid in"
            dataKey="contributed"
            stroke="var(--text-muted)"
            strokeWidth={2}
            strokeDasharray="4 3"
            dot={false}
            activeDot={{ r: 4, stroke: 'var(--surface)', strokeWidth: 2 }}
            isAnimationActive={false}
          />
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  )
}

interface ProjectionTooltipProps {
  active?: boolean
  payload?: { payload: Row }[]
  labels: Record<'band' | 'mid' | 'low' | 'high', string>
}

function ProjectionTooltip({ active, payload, labels }: ProjectionTooltipProps) {
  const r = active ? payload?.[0]?.payload : undefined
  if (!r) return null
  return (
    <div className="chart-tooltip">
      <div className="chart-tooltip-title">{r.year === 0 ? 'Now' : `In ${r.year} year${r.year === 1 ? '' : 's'}`}</div>
      <dl>
        <dt>{labels.high}</dt>
        <dd className="num">{formatMoney(r.high, 'GBP')}</dd>
        <dt>
          <span className="swatch swatch-projection" />
          {labels.mid}
        </dt>
        <dd className="num">{formatMoney(r.mid, 'GBP')}</dd>
        <dt>{labels.low}</dt>
        <dd className="num">{formatMoney(r.low, 'GBP')}</dd>
        <dt>
          <span className="swatch swatch-paid" />
          Paid in
        </dt>
        <dd className="num">{formatMoney(r.contributed, 'GBP')}</dd>
      </dl>
    </div>
  )
}

function clamp(n: number, lo: number, hi: number) {
  return Number.isFinite(n) ? Math.min(hi, Math.max(lo, n)) : lo
}
