import { useParams } from 'react-router'
import { useCompany, useQuotes } from '../api/hooks'
import { FeedList } from '../components/FeedList'
import { changeClass, formatLondonTime, formatPercent, formatPrice } from '../lib/format'

export function CompanyPage() {
  const symbol = (useParams().symbol ?? '').toUpperCase()
  const company = useCompany(symbol)
  const quotes = useQuotes(symbol ? [symbol] : [])
  const quote = quotes.data?.[symbol]

  if (company.isPending) return <p>Loading…</p>
  if (company.isError) return <p>{company.error.message}</p>
  const c = company.data

  return (
    <div className="company-page">
      <header>
        {c.logoUrl && <img src={c.logoUrl} alt="" width={40} height={40} />}
        <h1>
          {c.name} <span className="muted">{c.symbol}</span>
        </h1>
        <p>
          {c.exchangeName ?? c.exchangeMic} · {c.market === 'UK' ? 'London' : 'United States'}
          {c.industry && ` · ${c.industry}`}
        </p>
        {quote && (
          <p className="company-quote">
            <strong>{formatPrice(quote.price, quote.currency)}</strong>{' '}
            <span className={changeClass(quote.changePercent)}>{formatPercent(quote.changePercent)}</span>
            {quote.asOf && <span className="muted"> as of {formatLondonTime(quote.asOf)}</span>}
          </p>
        )}
      </header>

      <dl className="identifiers">
        {c.lei && (
          <>
            <dt>LEI</dt>
            <dd>
              <a href={`https://search.gleif.org/#/record/${c.lei}`} target="_blank" rel="noopener noreferrer">
                {c.lei}
              </a>
            </dd>
          </>
        )}
        {c.companiesHouseNumber && (
          <>
            <dt>Companies House</dt>
            <dd>
              <a
                href={`https://find-and-update.company-information.service.gov.uk/company/${c.companiesHouseNumber}`}
                target="_blank"
                rel="noopener noreferrer"
              >
                {c.companiesHouseNumber}
              </a>
            </dd>
          </>
        )}
        {c.cik && (
          <>
            <dt>SEC CIK</dt>
            <dd>
              <a
                href={`https://www.sec.gov/cgi-bin/browse-edgar?action=getcompany&CIK=${c.cik}`}
                target="_blank"
                rel="noopener noreferrer"
              >
                {c.cik}
              </a>
            </dd>
          </>
        )}
        {c.market === 'UK' && !c.lei && (
          <>
            <dt>LEI</dt>
            <dd>Not found automatically, so RNS announcements can’t be fetched for this company.</dd>
          </>
        )}
        <dt>Matched in headlines as</dt>
        <dd>{[c.name, ...c.aliases].join(', ')}</dd>
      </dl>

      <h2>News and announcements</h2>
      <FeedList base={{ symbol: c.symbol }} showStatusFilter={false} />
    </div>
  )
}
