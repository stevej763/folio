import { Link } from 'react-router'
import { usePortfolio } from '../api/hooks'
import { changeClass, formatMoney, formatPercent, formatPrice } from '../lib/format'
import { signed } from '../lib/summary'

/** Owned holdings valued in their own currency and in pounds, with a GBP total. */
export function HoldingsTable() {
  const { data, isPending, isError } = usePortfolio()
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
                <th scope="col" className="num">Shares</th>
                <th scope="col" className="num">Price</th>
                <th scope="col" className="num">Today</th>
                <th scope="col" className="num col-native">Value</th>
                <th scope="col" className="num">Value (£)</th>
                <th scope="col" className="num">Gain (£)</th>
                <th scope="col" className="num">Gain %</th>
              </tr>
            </thead>
            <tbody>
              {[0, 1, 2].map((row) => (
                <tr key={row}>
                  <td className="cell-company">
                    <span className="skeleton skeleton-short" />
                    {' '}
                    <span className="skeleton skeleton-long" />
                  </td>
                  <td className="num" data-label="Shares"><span className="skeleton skeleton-short" /></td>
                  <td className="num" data-label="Price"><span className="skeleton skeleton-medium" /></td>
                  <td className="num" data-label="Today"><span className="skeleton skeleton-short" /></td>
                  <td className="num col-native" data-label="Value"><span className="skeleton skeleton-medium" /></td>
                  <td className="num" data-label="Value (£)"><span className="skeleton skeleton-medium" /></td>
                  <td className="num" data-label="Gain (£)"><span className="skeleton skeleton-medium" /></td>
                  <td className="num" data-label="Gain %"><span className="skeleton skeleton-short" /></td>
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
  const { totals } = data
  return (
    <div className="table-wrap">
      <table className="holdings data-table">
        <thead>
          <tr>
            <th scope="col">Company</th>
            <th scope="col" className="num">Shares</th>
            <th scope="col" className="num">Price</th>
            <th scope="col" className="num">Today</th>
            <th scope="col" className="num col-native">Value</th>
            <th scope="col" className="num">Value (£)</th>
            <th scope="col" className="num">Gain (£)</th>
            <th scope="col" className="num">Gain %</th>
          </tr>
        </thead>
        <tbody>
          {data.holdings.map((h) => (
            <tr key={h.symbol}>
              <td className="cell-company">
                <Link to={`/company/${h.symbol}`} className="symbol">
                  {h.symbol}
                </Link>{' '}
                <span className="company-name muted">{h.name}</span>
              </td>
              <td className="num" data-label="Shares">{h.shares.toLocaleString('en-GB')}</td>
              <td className="num" data-label="Price">{formatPrice(h.price, h.priceCurrency)}</td>
              <td className={`num ${changeClass(h.dayChangePercent)}`} data-label="Today">
                {formatPercent(h.dayChangePercent)}
              </td>
              <td className={`num col-native${h.currency === 'GBP' ? ' same-currency' : ''}`} data-label="Value">
                {formatMoney(h.value, h.currency)}
              </td>
              <td className="num" data-label="Value (£)">{formatMoney(h.valueGbp, 'GBP')}</td>
              <td className={`num ${changeClass(h.gainGbp)}`} data-label="Gain (£)">
                {signed(formatMoney(h.gainGbp, 'GBP'), h.gainGbp)}
              </td>
              <td className={`num ${changeClass(h.gainPercent)}`} data-label="Gain %">
                {formatPercent(h.gainPercent)}
              </td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="total-row">
            <th scope="row" colSpan={5}>
              Total
            </th>
            <td className="num" data-label="Value (£)">{formatMoney(totals.valueGbp, 'GBP')}</td>
            <td className={`num ${changeClass(totals.gainGbp)}`} data-label="Gain (£)">
              {signed(formatMoney(totals.gainGbp, 'GBP'), totals.gainGbp)}
            </td>
            <td className={`num ${changeClass(totals.gainPercent)}`} data-label="Gain %">
              {formatPercent(totals.gainPercent)}
            </td>
          </tr>
          {(!totals.complete || data.fxDate) && (
            <tr className="table-note">
              <td colSpan={8} className="muted">
                {!totals.complete && 'Some prices or costs are missing, so totals are partial. '}
                {data.fxDate && `£ values use ECB exchange rates from ${data.fxDate}.`}
              </td>
            </tr>
          )}
        </tfoot>
      </table>
    </div>
  )
}
