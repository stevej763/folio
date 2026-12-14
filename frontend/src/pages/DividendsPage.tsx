import { Link } from 'react-router'
import { useBrokerDividends, useDividendSummary, useTrading212Status } from '../api/hooks'
import type { DividendSummary } from '../api/types'
import { formatDate, formatMoney, formatPrice } from '../lib/format'

/** Dividends paid into Trading 212: totals by year and by company, and every payment. */
export function DividendsPage() {
  const status = useTrading212Status()
  const summary = useDividendSummary()
  const payments = useBrokerDividends()

  const notSetUp = status.data && !status.data.configured
  return (
    <div className="page dividends-page">
      <header className="page-header">
        <h1>Dividends</h1>
        <p>Paid into your Trading 212 accounts, in the account currency.</p>
      </header>
      {notSetUp ? (
        <p className="state state-empty">Connect Trading 212 (see Status) to see your dividends.</p>
      ) : summary.isPending ? (
        <p className="state state-loading">Loading…</p>
      ) : summary.isError ? (
        <p className="state state-error">Could not load dividends.</p>
      ) : summary.data.length === 0 ? (
        <p className="state state-empty">No dividends yet. They appear here after Trading 212 pays them.</p>
      ) : (
        <>
          {summary.data.map((s) => (
            <Summary key={s.currency} summary={s} />
          ))}
          <section className="panel" aria-labelledby="payments-heading">
            <h2 id="payments-heading" className="panel-title">
              Payments
            </h2>
            <div className="table-scroll">
              <div className="table-wrap">
                <table className="data-table dividend-payments">
                  <thead>
                    <tr>
                      <th scope="col">Paid</th>
                      <th scope="col">Company</th>
                      <th scope="col" className="num">
                        Shares
                      </th>
                      <th scope="col" className="num">
                        Per share
                      </th>
                      <th scope="col" className="num">
                        Received
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    {payments.data?.map((d) => (
                      <tr key={`${d.account}-${d.paidOn}-${d.ticker}-${d.amount}`}>
                        <td className="muted">
                          <time dateTime={d.paidOn}>{formatDate(d.paidOn)}</time>
                        </td>
                        <td>
                          <CompanyName symbol={d.symbol} name={d.name} ticker={d.ticker} />
                        </td>
                        <td className="num">
                          {d.quantity?.toLocaleString('en-GB', { maximumFractionDigits: 6 }) ?? '–'}
                        </td>
                        <td className="num">{formatPrice(d.grossPerShare, d.tickerCurrency)}</td>
                        <td className="num">{formatMoney(d.amount, d.currency)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </section>
        </>
      )}
    </div>
  )
}

function Summary({ summary: s }: { summary: DividendSummary }) {
  return (
    <div className="dividends-summary">
      <dl className="summary-figures">
        <div className="summary-figure summary-value">
          <dt>Total received</dt>
          <dd className="num">{formatMoney(s.total, s.currency)}</dd>
        </div>
        <div className="summary-figure">
          <dt>Last 12 months</dt>
          <dd className="num">{formatMoney(s.last12Months, s.currency)}</dd>
        </div>
      </dl>
      <div className="dividends-columns">
        <section className="panel" aria-labelledby={`years-${s.currency}`}>
          <h2 id={`years-${s.currency}`} className="panel-title">
            By year
          </h2>
          <table className="data-table">
            <thead>
              <tr>
                <th scope="col">Year</th>
                <th scope="col" className="num">
                  Payments
                </th>
                <th scope="col" className="num">
                  Received
                </th>
              </tr>
            </thead>
            <tbody>
              {s.byYear.map((y) => (
                <tr key={y.year}>
                  <td className="year">{y.year}</td>
                  <td className="num">{y.payments}</td>
                  <td className="num">{formatMoney(y.amount, s.currency)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
        <section className="panel" aria-labelledby={`companies-${s.currency}`}>
          <h2 id={`companies-${s.currency}`} className="panel-title">
            By company
          </h2>
          <table className="data-table">
            <thead>
              <tr>
                <th scope="col">Company</th>
                <th scope="col" className="num">
                  Payments
                </th>
                <th scope="col">Last paid</th>
                <th scope="col" className="num">
                  Received
                </th>
              </tr>
            </thead>
            <tbody>
              {s.byCompany.map((c) => (
                <tr key={c.ticker}>
                  <td>
                    <CompanyName symbol={c.symbol} name={c.name} ticker={c.ticker} />
                  </td>
                  <td className="num">{c.payments}</td>
                  <td className="muted">{formatDate(c.lastPaidOn)}</td>
                  <td className="num">{formatMoney(c.amount, s.currency)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      </div>
    </div>
  )
}

/** Links to the company page when the ticker maps to a supported listing; otherwise T212's ticker. */
function CompanyName({ symbol, name, ticker }: { symbol: string | null; name: string | null; ticker: string }) {
  return symbol ? (
    <>
      <Link to={`/company/${symbol}`} className="symbol">
        {symbol}
      </Link>
      {name && <span className="muted"> {name}</span>}
    </>
  ) : (
    <>
      <span className="symbol">{ticker}</span>
      {name && <span className="muted"> {name}</span>}
    </>
  )
}
