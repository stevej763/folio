import type { CSSProperties } from 'react'
import { Link } from 'react-router'
import { usePortfolio } from '../api/hooks'
import type { Holding } from '../api/types'
import { PHONE, useMediaQuery } from '../hooks/useMediaQuery'
import { useTableFilter } from '../hooks/useTableFilter'
import { changeClass, formatMoney, formatPercent, formatPrice } from '../lib/format'
import { filterHoldings, groupHoldings, isFiltering, type Subtotal, subtotal, weight } from '../lib/holdings'
import { signed } from '../lib/summary'
import { HoldingsList, HoldingsListSkeleton } from './HoldingsList'
import { TableFilters } from './TableFilters'

/**
 * Owned holdings valued in pounds (US rows also in dollars), with each one's weight in the portfolio,
 * grouped into stocks and ETFs & funds, each with a subtotal, and a GBP total. Filters narrow the rows;
 * the total then covers only what is shown. Phones get the same as a compact list (HoldingsList).
 */
export function HoldingsTable() {
  const { data, isPending, isError } = usePortfolio()
  const [filter, setFilter, clearFilter] = useTableFilter()
  const phone = useMediaQuery(PHONE)
  if (isPending && phone) {
    return (
      <>
        <p className="visually-hidden" role="status">
          Loading holdings…
        </p>
        <div aria-busy="true">
          <HoldingsListSkeleton />
        </div>
      </>
    )
  }
  if (isPending) {
    return (
      <>
        <p className="visually-hidden" role="status">
          Loading holdings…
        </p>
        <div className="table-wrap" aria-busy="true">
          <table className="holdings data-table holdings-skeleton" aria-hidden="true">
            <thead>
              <tr>
                <th scope="col">Company</th>
                <th scope="col" className="num">
                  Shares
                </th>
                <th scope="col" className="num">
                  Price
                </th>
                <th scope="col" className="num">
                  Today
                </th>
                <th scope="col" className="num">
                  Value (£)
                </th>
                <th scope="col">Weight</th>
                <th scope="col" className="num">
                  Gain (£)
                </th>
                <th scope="col" className="num">
                  Gain %
                </th>
              </tr>
            </thead>
            <tbody>
              {[0, 1, 2].map((row) => (
                <tr key={row}>
                  <td className="cell-company">
                    <span className="skeleton skeleton-short" /> <span className="skeleton skeleton-long" />
                  </td>
                  <td className="num" data-label="Shares">
                    <span className="skeleton skeleton-short" />
                  </td>
                  <td className="num" data-label="Price">
                    <span className="skeleton skeleton-medium" />
                  </td>
                  <td className="num" data-label="Today">
                    <span className="skeleton skeleton-short" />
                  </td>
                  <td className="num" data-label="Value (£)">
                    <span className="skeleton skeleton-medium" />
                  </td>
                  <td className="cell-weight" data-label="Weight">
                    <span className="skeleton skeleton-short" />
                  </td>
                  <td className="num" data-label="Gain (£)">
                    <span className="skeleton skeleton-medium" />
                  </td>
                  <td className="num" data-label="Gain %">
                    <span className="skeleton skeleton-short" />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </>
    )
  }
  if (isError && !data) return <p className="state state-error">Could not load holdings.</p>
  if (data.holdings.length === 0) {
    return (
      <p className="state state-empty">
        No holdings yet. <Link to="/watchlist">Add shares you own</Link> to see their value here.
      </p>
    )
  }
  const filtering = isFiltering(filter)
  const shown = filterHoldings(data.holdings, filter)
  const groups = groupHoldings(shown)
  // With one kind of holding there's nothing to tell apart: no group headings or subtotals.
  const grouped = groups.length > 1
  const total: Subtotal = filtering ? subtotal(shown) : data.totals
  const portfolioGbp = data.totals.valueGbp
  const note = (!total.complete || data.fxDate || filtering) && (
    <>
      {filtering && `Showing ${shown.length} of ${data.holdings.length} holdings. `}
      {!total.complete && 'Some prices or costs are missing, so totals are partial. '}
      {data.fxDate && `£ values use ECB exchange rates from ${data.fxDate}.`}
    </>
  )
  const totalLabel = filtering ? 'Total shown' : 'Total'
  return (
    <>
      <TableFilters filter={filter} onChange={setFilter} onClear={clearFilter} noun="holdings" />
      {shown.length === 0 ? (
        <p className="state state-empty">
          No holdings match these filters.{' '}
          <button type="button" onClick={clearFilter}>
            Clear filters
          </button>
        </p>
      ) : phone ? (
        <>
          <HoldingsList groups={groups} grouped={grouped} total={total} totalLabel={totalLabel} />
          {note && <p className="panel-note">{note}</p>}
        </>
      ) : (
        <div className="table-wrap">
          <table className="holdings data-table">
            <thead>
              <tr>
                <th scope="col">Company</th>
                <th scope="col" className="num">
                  Shares
                </th>
                <th scope="col" className="num">
                  Price
                </th>
                <th scope="col" className="num">
                  Today
                </th>
                <th scope="col" className="num">
                  Value (£)
                </th>
                <th scope="col">Weight</th>
                <th scope="col" className="num">
                  Gain (£)
                </th>
                <th scope="col" className="num">
                  Gain %
                </th>
              </tr>
            </thead>
            {groups.map((g) => (
              <tbody key={g.group} className={grouped ? 'holding-group' : undefined}>
                {grouped && (
                  <tr className="group-row">
                    <th scope="rowgroup" colSpan={8}>
                      {g.label} <span className="group-count">{g.rows.length}</span>
                    </th>
                  </tr>
                )}
                {g.rows.map((h) => (
                  <HoldingRow key={h.symbol} h={h} portfolioGbp={portfolioGbp} />
                ))}
                {grouped && (
                  <tr className="subtotal-row">
                    <th scope="row" colSpan={4}>
                      {g.label} subtotal
                    </th>
                    <TotalCells total={g.subtotal} portfolioGbp={portfolioGbp} />
                  </tr>
                )}
              </tbody>
            ))}
            <tfoot>
              <tr className="total-row">
                <th scope="row" colSpan={4}>
                  {totalLabel}
                </th>
                <TotalCells total={total} portfolioGbp={portfolioGbp} />
              </tr>
              {note && (
                <tr className="table-note">
                  <td colSpan={8} className="muted">
                    {note}
                  </td>
                </tr>
              )}
            </tfoot>
          </table>
        </div>
      )}
    </>
  )
}

function HoldingRow({ h, portfolioGbp }: { h: Holding; portfolioGbp: number }) {
  return (
    <tr>
      <td className="cell-company">
        <Link to={`/company/${h.symbol}`} className="symbol">
          {h.symbol}
        </Link>{' '}
        <span className="company-name muted">{h.name}</span>
      </td>
      <td className="num" data-label="Shares">
        {h.shares.toLocaleString('en-GB')}
      </td>
      <td className="num" data-label="Price">
        {formatPrice(h.price, h.priceCurrency)}
      </td>
      <td className={`num ${changeClass(h.dayChangePercent)}`} data-label="Today">
        {formatPercent(h.dayChangePercent)}
      </td>
      <td className="num" data-label="Value (£)">
        {formatMoney(h.valueGbp, 'GBP')}
        {h.currency !== 'GBP' && <span className="value-native">{formatMoney(h.value, h.currency)}</span>}
      </td>
      <WeightCell value={weight(h.valueGbp, portfolioGbp)} />
      <td className={`num ${changeClass(h.gainGbp)}`} data-label="Gain (£)">
        {signed(formatMoney(h.gainGbp, 'GBP'), h.gainGbp)}
      </td>
      <td className={`num ${changeClass(h.gainPercent)}`} data-label="Gain %">
        {formatPercent(h.gainPercent)}
      </td>
    </tr>
  )
}

function TotalCells({ total, portfolioGbp }: { total: Subtotal; portfolioGbp: number }) {
  return (
    <>
      <td className="num" data-label="Value (£)">
        {formatMoney(total.valueGbp, 'GBP')}
      </td>
      <WeightCell value={weight(total.valueGbp, portfolioGbp)} />
      <td className={`num ${changeClass(total.gainGbp)}`} data-label="Gain (£)">
        {signed(formatMoney(total.gainGbp, 'GBP'), total.gainGbp)}
      </td>
      <td className={`num ${changeClass(total.gainPercent)}`} data-label="Gain %">
        {formatPercent(total.gainPercent)}
      </td>
    </>
  )
}

/** Share of the whole portfolio: a small bar, then the percentage. */
function WeightCell({ value }: { value: number | null }) {
  if (value === null) {
    return (
      <td className="cell-weight" data-label="Weight">
        –
      </td>
    )
  }
  const width = `${Math.min(100, Math.max(0, value))}%`
  return (
    <td className="cell-weight" data-label="Weight">
      <span className="weight-bar" style={{ '--w': width } as CSSProperties} aria-hidden="true" />
      {formatPercent(value, false, 1)}
    </td>
  )
}
