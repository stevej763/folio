import { useBrokerDividends, useBrokerOrders } from '../api/hooks'
import { formatDate, formatMoney, formatPrice } from '../lib/format'

/** Your Trading 212 buys and sells of one company, newest first. Hidden when there are none. */
export function CompanyTrades({ symbol }: { symbol: string }) {
  const { data } = useBrokerOrders(symbol)
  if (!data || data.length === 0) return null
  return (
    <section className="panel company-history company-trades" aria-labelledby="trades-heading">
      <h2 id="trades-heading" className="panel-title">
        Your trades
      </h2>
      <div className="table-wrap">
        <table className="history-table">
          <thead>
            <tr>
              <th scope="col">Date</th>
              <th scope="col">Trade</th>
              <th scope="col" className="num">
                Price
              </th>
              <th scope="col" className="num">
                Value
              </th>
            </tr>
          </thead>
          <tbody>
            {data.map((o) => (
              <tr key={`${o.account}-${o.filledAt}-${o.quantity}`}>
                <td className="muted">
                  <time dateTime={o.filledAt}>{formatDate(o.filledAt)}</time>
                </td>
                <td>
                  <span className={`trade-side ${o.side === 'BUY' ? 'buy' : 'sell'}`}>
                    {o.side === 'BUY' ? 'Buy' : 'Sell'}
                  </span>{' '}
                  <span className="num">{o.quantity.toLocaleString('en-GB', { maximumFractionDigits: 6 })}</span>
                </td>
                <td className="num">{formatPrice(o.price, o.priceCurrency)}</td>
                <td
                  className="num"
                  title={o.fees ? `Includes ${formatMoney(o.fees, o.walletCurrency)} charges` : undefined}
                >
                  {formatMoney(o.netValue, o.walletCurrency)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}

/** Dividends this company has paid you, with the total. Hidden when there are none. */
export function CompanyDividends({ symbol }: { symbol: string }) {
  const { data } = useBrokerDividends(symbol)
  if (!data || data.length === 0) return null
  const currency = data[0].currency
  const sameCurrency = data.every((d) => d.currency === currency)
  const total = data.reduce((sum, d) => sum + d.amount, 0)
  return (
    <section className="panel company-history company-dividends" aria-labelledby="company-dividends-heading">
      <h2 id="company-dividends-heading" className="panel-title">
        Dividends received
      </h2>
      {sameCurrency && (
        <p className="history-total">
          <span className="num">{formatMoney(total, currency)}</span>{' '}
          <span className="muted">
            from {data.length} payment{data.length === 1 ? '' : 's'}
          </span>
        </p>
      )}
      <div className="table-wrap">
        <table className="history-table">
          <thead>
            <tr>
              <th scope="col">Paid</th>
              <th scope="col" className="num">
                Per share
              </th>
              <th scope="col" className="num">
                Received
              </th>
            </tr>
          </thead>
          <tbody>
            {data.map((d) => (
              <tr key={`${d.account}-${d.paidOn}-${d.amount}`}>
                <td className="muted">
                  <time dateTime={d.paidOn}>{formatDate(d.paidOn)}</time>
                </td>
                <td className="num">{formatPrice(d.grossPerShare, d.tickerCurrency)}</td>
                <td className="num">{formatMoney(d.amount, d.currency)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}
