import { useParams } from 'react-router'
import { useCompany, useQuotes, useUpdateAssetType } from '../api/hooks'
import type { AssetType, Company } from '../api/types'
import { CompanyDividends, CompanyTrades } from '../components/CompanyHistory'
import { FeedList } from '../components/FeedList'
import { changeClass, formatLondonTime, formatPercent, formatPrice } from '../lib/format'

export function CompanyPage() {
  const symbol = (useParams().symbol ?? '').toUpperCase()
  const company = useCompany(symbol)
  const quotes = useQuotes(symbol ? [symbol] : [])
  const quote = quotes.data?.[symbol]

  if (company.isPending) return <p className="state state-loading">Loading…</p>
  if (company.isError) return <p className="state state-error">{company.error.message}</p>
  const c = company.data

  return (
    <div className="page company-page">
      <header className="company-header">
        {c.logoUrl ? (
          <img className="company-logo" src={c.logoUrl} alt="" width={48} height={48} />
        ) : (
          <span className="company-monogram" aria-hidden="true">
            {monogram(c)}
          </span>
        )}
        <div className="company-title">
          <h1>
            {c.name} <span className="symbol">{c.symbol}</span>
          </h1>
          <p className="company-facts">
            {c.exchangeName ?? c.exchangeMic} · {c.market === 'UK' ? 'London' : 'United States'}
            {c.industry && ` · ${c.industry}`}
          </p>
        </div>
        {quote && (
          <p className="company-quote">
            <strong className="quote-price num">{formatPrice(quote.price, quote.currency)}</strong>{' '}
            <span className={`quote-change num ${changeClass(quote.changePercent)}`}>
              {formatPercent(quote.changePercent)}
            </span>
            {quote.asOf && <span className="quote-asof"> as of {formatLondonTime(quote.asOf)}</span>}
          </p>
        )}
      </header>

      {c.market === 'UK' && !c.lei && (
        <p className="callout" role="note">
          <strong>No LEI found.</strong> RNS announcements can’t be fetched for this company until it has one; news and
          Companies House filings still arrive.
        </p>
      )}

      <div className="company-body">
        <div className="company-side">
          <CompanyTrades symbol={c.symbol} />
          <CompanyDividends symbol={c.symbol} />
          <aside className="panel company-reference" aria-labelledby="reference-heading">
            <h2 id="reference-heading" className="panel-title">
              Reference
            </h2>
            <dl className="identifiers">
              <dt>Type</dt>
              <dd>
                <AssetTypeSelect company={c} />
              </dd>
              <dt>LEI</dt>
              <dd>
                {c.lei ? (
                  <a href={`https://search.gleif.org/#/record/${c.lei}`} target="_blank" rel="noopener noreferrer">
                    {c.lei}
                  </a>
                ) : (
                  <span className="muted">{c.market === 'UK' ? 'Not found automatically' : '–'}</span>
                )}
              </dd>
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
              <dt>Matched in headlines as</dt>
              <dd>{[c.name, ...c.aliases].join(', ')}</dd>
            </dl>
          </aside>
        </div>

        <section className="panel panel-feed" aria-labelledby="company-news-heading">
          <h2 id="company-news-heading" className="panel-title">
            News and announcements
          </h2>
          <FeedList base={{ symbol: c.symbol }} showStatusFilter={false} />
        </section>
      </div>
    </div>
  )
}

/** Up to two letters from the company name (skipping "plc" and the like), for companies without a logo. */
function monogram(c: Company): string {
  const words = c.name
    .replace(/[^\p{L}\p{N}\s-]/gu, '')
    .split(/[\s-]+/)
    .filter((w) => w && !/^(plc|p\.?l\.?c|group|holdings|inc|corporation|limited|ltd|the)$/i.test(w))
  const letters = words.slice(0, 2).map((w) => w[0])
  return (letters.join('') || c.baseSymbol.slice(0, 2)).toUpperCase()
}

/** Stock / ETF / fund. Worked out from Yahoo, which calls investment trusts shares, so it can be changed here. */
function AssetTypeSelect({ company }: { company: Company }) {
  const update = useUpdateAssetType(company.symbol)
  return (
    <>
      <select
        aria-label="Type"
        value={company.assetType ?? 'STOCK'}
        disabled={update.isPending}
        onChange={(e) => update.mutate(e.target.value as AssetType)}
      >
        <option value="STOCK">Stock</option>
        <option value="ETF">ETF</option>
        <option value="FUND">Fund or investment trust</option>
      </select>
      {update.isError && (
        <span className="error" role="alert">
          {' '}
          {update.error.message}
        </span>
      )}
    </>
  )
}
