import { Link } from 'react-router'
import type { Holding } from '../api/types'
import { changeClass, formatMoney, formatPercent } from '../lib/format'
import { compactGain, type Subtotal } from '../lib/holdings'

export interface HoldingsGroup {
  group: string
  label: string
  rows: Holding[]
  subtotal: Subtotal
}

interface Props {
  groups: HoldingsGroup[]
  /** More than one kind of holding: subtotals after each group. */
  grouped: boolean
  total: Subtotal
  totalLabel: string
}

/**
 * Phones: holdings as compact rows, one link per holding. Symbol and name on the left, today's move in
 * the middle, value over gain on the right; a subtotal after each group and the total at the end.
 */
export function HoldingsList({ groups, grouped, total, totalLabel }: Props) {
  return (
    <div className="holdings-list">
      {groups.map((g) => (
        <section key={g.group} className="hl-group" aria-label={`${g.label}, ${g.rows.length}`}>
          <div className="hl-head" aria-hidden="true">
            <span className="hl-main">
              {g.label} · {g.rows.length}
            </span>
            <span className="hl-today">Today</span>
            <span className="hl-value">Value / gain</span>
          </div>
          <ul className="hl-rows">
            {g.rows.map((h) => (
              <li key={h.symbol}>
                <HoldingLink h={h} />
              </li>
            ))}
          </ul>
          {grouped && <TotalLine className="hl-subtotal" label={`${g.label} subtotal`} total={g.subtotal} />}
        </section>
      ))}
      <TotalLine className="hl-total" label={totalLabel} total={total} />
    </div>
  )
}

function HoldingLink({ h }: { h: Holding }) {
  return (
    <Link to={`/company/${h.symbol}`} className="hl-row">
      <span className="hl-main">
        <span className="hl-symbol">{h.symbol}</span>
        <span className="hl-name">
          {h.name}
          {h.currency !== 'GBP' && ` · ${formatMoney(h.value, h.currency)}`}
        </span>
      </span>
      <span className={`hl-today num ${changeClass(h.dayChangePercent)}`}>
        <span className="visually-hidden">Today </span>
        {formatPercent(h.dayChangePercent)}
      </span>
      <span className="hl-value">
        <span className="hl-amount num">
          <span className="visually-hidden">Value </span>
          {formatMoney(h.valueGbp, 'GBP')}
        </span>
        <span className={`hl-gain num ${changeClass(h.gainGbp)}`}>
          <span className="visually-hidden">Gain </span>
          {compactGain(h.gainGbp, h.gainPercent)}
        </span>
      </span>
    </Link>
  )
}

function TotalLine({ className, label, total }: { className: string; label: string; total: Subtotal }) {
  return (
    <p className={`hl-line ${className}`}>
      <span className="hl-main">{label}</span>
      <span className="hl-today" />
      <span className="hl-value">
        <span className="hl-amount num">{formatMoney(total.valueGbp, 'GBP')}</span>
        <span className={`hl-gain num ${changeClass(total.gainGbp)}`}>
          {compactGain(total.gainGbp, total.gainPercent)}
        </span>
      </span>
    </p>
  )
}

/** Loading: three placeholder rows in the same layout. */
export function HoldingsListSkeleton() {
  return (
    <ul className="hl-rows holdings-list-skeleton" aria-hidden="true">
      {[0, 1, 2].map((row) => (
        <li key={row} className="hl-row">
          <span className="hl-main">
            <span className="skeleton skeleton-short" />
            <span className="skeleton skeleton-long" />
          </span>
          <span className="hl-today">
            <span className="skeleton skeleton-short" />
          </span>
          <span className="hl-value">
            <span className="skeleton skeleton-medium" />
            <span className="skeleton skeleton-medium" />
          </span>
        </li>
      ))}
    </ul>
  )
}
