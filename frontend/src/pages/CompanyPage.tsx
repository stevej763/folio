import type { KeyboardEvent } from 'react'
import { useParams, useSearchParams } from 'react-router'
import { useCompany, usePortfolio, useQuotes, useUpdateAssetType } from '../api/hooks'
import type { AssetType, Company, Holding } from '../api/types'
import { CompanyDividends, CompanyTrades } from '../components/CompanyHistory'
import { FeedList } from '../components/FeedList'
import { changeClass, formatLondonTime, formatMoney, formatPercent, formatPrice } from '../lib/format'

const TABS = [
  { id: 'news', label: 'News' },
  { id: 'trades', label: 'Trades' },
  { id: 'dividends', label: 'Dividends' },
  { id: 'info', label: 'Info' },
] as const
type Tab = (typeof TABS)[number]['id']

export function CompanyPage() {
  const symbol = (useParams().symbol ?? '').toUpperCase()
  const company = useCompany(symbol)
  const quotes = useQuotes(symbol ? [symbol] : [])
  const quote = quotes.data?.[symbol]
  const holding = usePortfolio().data?.holdings.find((h) => h.symbol === symbol)
  // Phones show one part of the page at a time, picked with tabs kept in ?tab=.
  const [params, setParams] = useSearchParams()
  const tab: Tab = TABS.find((t) => t.id === params.get('tab'))?.id ?? 'news'

  function show(next: Tab) {
    if (next === tab) return
    setParams((p) => {
      const copy = new URLSearchParams(p)
      if (next === 'news') copy.delete('tab')
      else copy.set('tab', next)
      return copy
    })
  }

  function onTabKeyDown(e: KeyboardEvent<HTMLDivElement>) {
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return
    e.preventDefault()
    const at = TABS.findIndex((t) => t.id === tab)
    const next = TABS[(at + (e.key === 'ArrowRight' ? 1 : TABS.length - 1)) % TABS.length].id
    show(next)
    document.getElementById(`company-tab-${next}`)?.focus()
  }

  if (company.isPending) return <p className="state state-loading">Loading…</p>
  if (company.isError) return <p className="state state-error">{company.error.message}</p>
  const c = company.data

  return (
    <div className="page company-page" data-tab={tab}>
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

      {holding && <YourPosition holding={holding} />}

      <div className="company-tabs" role="tablist" aria-label="Company" onKeyDown={onTabKeyDown}>
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            role="tab"
            id={`company-tab-${t.id}`}
            aria-selected={tab === t.id}
            tabIndex={tab === t.id ? 0 : -1}
            onClick={() => show(t.id)}
          >
            {t.label}
          </button>
        ))}
      </div>

      {c.market === 'UK' && !c.lei && (
        <p className="callout lei-callout" role="note">
          <strong>No LEI found.</strong> RNS announcements can’t be fetched for this company until it has one; news and
          Companies House filings still arrive.
        </p>
      )}

      <div className="company-body">
        <div className="company-side">
          <CompanyTrades symbol={c.symbol} />
          <CompanyDividends symbol={c.symbol} />
          {/* Phones, when that tab's panel has nothing to show. */}
          <p className="state state-empty tab-empty tab-empty-trades">No Trading 212 trades for this company.</p>
          <p className="state state-empty tab-empty tab-empty-dividends">No dividends from this company yet.</p>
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

/** Phones: shares, average price, value and gain for a company you hold. */
function YourPosition({ holding: h }: { holding: Holding }) {
  const avg = h.cost !== null && h.shares ? h.cost / h.shares : null
  // Shown like the price: London in pence.
  const pence = h.priceCurrency === 'GBX' || h.priceCurrency === 'GBp'
  const avgText = avg === null ? '–' : pence ? formatPrice(avg * 100, 'GBX') : formatPrice(avg, h.currency)
  return (
    <section className="your-position" aria-labelledby="position-heading">
      <h2 id="position-heading" className="position-title">
        Your position
      </h2>
      <dl>
        <div>
          <dt>Shares</dt>
          <dd className="num">{h.shares.toLocaleString('en-GB', { maximumFractionDigits: 6 })}</dd>
        </div>
        <div>
          <dt>Avg</dt>
          <dd className="num">{avgText}</dd>
        </div>
        <div>
          <dt>Value</dt>
          <dd className="num">{formatMoney(h.valueGbp, 'GBP')}</dd>
        </div>
        <div>
          <dt>Gain %</dt>
          <dd className={`num ${changeClass(h.gainPercent)}`}>{formatPercent(h.gainPercent)}</dd>
        </div>
      </dl>
    </section>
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
