import { Link } from 'react-router'
import { usePortfolio } from '../api/hooks'
import { changeClass, formatMoney, formatPercent, formatPrice } from '../lib/format'

/** Owned holdings valued in their own currency and in pounds, with a GBP total. */
export function HoldingsTable() {
  const { data, isPending, isError } = usePortfolio()
  if (isPending) return <p>Loading holdings…</p>
  if (isError) return <p>Could not load holdings.</p>
  if (data.holdings.length === 0) {
    return (
      <p>
        No holdings yet. <Link to="/watchlist">Add shares you own</Link> to see their value here.
      </p>
    )
  }
  const { totals } = data
  return (
    <table className="holdings">
      <thead>
        <tr>
          <th>Company</th>
          <th>Shares</th>
          <th>Price</th>
          <th>Today</th>
          <th>Value</th>
          <th>Value (£)</th>
          <th>Gain (£)</th>
          <th>Gain %</th>
        </tr>
      </thead>
      <tbody>
        {data.holdings.map((h) => (
          <tr key={h.symbol}>
            <td>
              <Link to={`/company/${h.symbol}`}>{h.symbol}</Link> <span className="muted">{h.name}</span>
            </td>
            <td>{h.shares.toLocaleString('en-GB')}</td>
            <td>{formatPrice(h.price, h.priceCurrency)}</td>
            <td className={changeClass(h.dayChangePercent)}>{formatPercent(h.dayChangePercent)}</td>
            <td>{formatMoney(h.value, h.currency)}</td>
            <td>{formatMoney(h.valueGbp, 'GBP')}</td>
            <td className={changeClass(h.gainGbp)}>{formatMoney(h.gainGbp, 'GBP')}</td>
            <td className={changeClass(h.gainPercent)}>{formatPercent(h.gainPercent)}</td>
          </tr>
        ))}
      </tbody>
      <tfoot>
        <tr>
          <th colSpan={5}>Total</th>
          <th>{formatMoney(totals.valueGbp, 'GBP')}</th>
          <th className={changeClass(totals.gainGbp)}>{formatMoney(totals.gainGbp, 'GBP')}</th>
          <th className={changeClass(totals.gainPercent)}>{formatPercent(totals.gainPercent)}</th>
        </tr>
        {(!totals.complete || data.fxDate) && (
          <tr>
            <td colSpan={8} className="muted">
              {!totals.complete && 'Some prices or costs are missing, so totals are partial. '}
              {data.fxDate && `£ values use ECB exchange rates from ${data.fxDate}.`}
            </td>
          </tr>
        )}
      </tfoot>
    </table>
  )
}
