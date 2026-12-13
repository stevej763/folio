package app.newstracker.trading212;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.company.CompanyService;
import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.market.Market;
import app.newstracker.market.Symbols;
import app.newstracker.market.Symbols.ParsedSymbol;
import app.newstracker.trading212.Trading212Models.Instrument;
import app.newstracker.yahoo.YahooClient;

/**
 * Finds the company for a Trading 212 instrument and remembers the answer. The symbol read from T212's
 * ticker is tried first; if that isn't a real listing (T212 keeps some old tickers, e.g. {@code LSEl_EQ}
 * for what is now LSEG.L), the ISIN is searched on Yahoo, then Finnhub. Instruments with no supported
 * listing are retried after {@link #RETRY_UNMAPPED}, or on every forced sync.
 */
@Component
public class InstrumentResolver {

    private static final Logger log = LoggerFactory.getLogger(InstrumentResolver.class);
    static final Duration RETRY_UNMAPPED = Duration.ofHours(6);
    private static final Set<String> LISTED_TYPES = Set.of("EQUITY", "ETF");

    private final BrokerInstrumentRepository instruments;
    private final BrokerOrderRepository orders;
    private final BrokerDividendRepository dividends;
    private final CompanyService companies;
    private final YahooClient yahoo;
    private final FinnhubClient finnhub;

    public InstrumentResolver(BrokerInstrumentRepository instruments, BrokerOrderRepository orders,
                              BrokerDividendRepository dividends, CompanyService companies, YahooClient yahoo,
                              FinnhubClient finnhub) {
        this.instruments = instruments;
        this.orders = orders;
        this.dividends = dividends;
        this.companies = companies;
        this.yahoo = yahoo;
        this.finnhub = finnhub;
    }

    /**
     * The company id, creating the company the first time; empty when no supported listing is found. Not one
     * transaction: a failed candidate would otherwise mark it rollback-only and lose a later match.
     */
    public Optional<Long> resolve(Instrument instrument, boolean retryUnmapped, Instant now) {
        String ticker = instrument.ticker();
        BrokerInstrument known = instruments.findById(ticker).orElse(null);
        if (known != null && known.getCompanyId() != null) {
            return Optional.of(known.getCompanyId());
        }
        if (known != null && !retryUnmapped && known.getCheckedAt().isAfter(now.minus(RETRY_UNMAPPED))) {
            return Optional.empty();
        }

        Optional<ParsedSymbol> fromTicker = Trading212Symbols.toSymbol(ticker);
        Optional<Company> company = fromTicker.flatMap(this::company);
        if (company.isEmpty()) {
            Market market = fromTicker.map(ParsedSymbol::market).orElse(null);
            for (ParsedSymbol candidate : byIsin(instrument.isin(), market)) {
                if (fromTicker.isPresent() && candidate.symbol().equals(fromTicker.get().symbol())) {
                    continue;   // already tried
                }
                company = company(candidate);
                if (company.isPresent()) {
                    log.info("Trading 212 {} matched to {} by ISIN {}", ticker, candidate.symbol(), instrument.isin());
                    break;
                }
            }
        }
        if (company.isEmpty()) {
            log.info("No supported listing for Trading 212 instrument {} ({}, {})", ticker, instrument.name(),
                    instrument.isin());
        } else {
            // History stored before the match used a symbol guessed from the ticker: point it at the right company.
            String symbol = company.get().getSymbol();
            orders.updateSymbol(ticker, symbol);
            dividends.updateSymbol(ticker, symbol);
        }
        BrokerInstrument record = known == null ? new BrokerInstrument(ticker) : known;
        Long companyId = company.map(Company::getId).orElse(null);
        record.record(instrument.isin(), instrument.name(), instrument.currency(), companyId, now);
        instruments.save(record);
        return Optional.ofNullable(companyId);
    }

    /**
     * Listings for an ISIN, from Yahoo and then Finnhub, keeping only London and US ones. When the T212
     * ticker says which market it trades on, listings there come first.
     */
    private List<ParsedSymbol> byIsin(String isin, Market preferred) {
        if (isin == null || isin.isBlank()) {
            return List.of();
        }
        String query = isin.strip();
        Set<ParsedSymbol> found = new LinkedHashSet<>();
        try {
            yahoo.search(query).stream()
                    .filter(q -> q.quoteType() == null || LISTED_TYPES.contains(q.quoteType()))
                    .map(q -> Symbols.tryParse(q.symbol()))
                    .flatMap(Optional::stream)
                    .forEach(found::add);
        } catch (RuntimeException e) {
            log.warn("Yahoo ISIN search failed for {}: {}", query, e.getMessage());
        }
        if (finnhub.isConfigured()) {
            try {
                finnhub.search(query).stream()
                        .map(m -> Symbols.tryParse(m.symbol()))
                        .flatMap(Optional::stream)
                        .forEach(found::add);
            } catch (RuntimeException e) {
                log.warn("Finnhub ISIN search failed for {}: {}", query, e.getMessage());
            }
        }
        return found.stream()
                .sorted(java.util.Comparator.comparing((ParsedSymbol s) -> s.market() == preferred ? 0 : 1))
                .toList();
    }

    private Optional<Company> company(ParsedSymbol symbol) {
        try {
            return Optional.of(companies.getOrCreate(symbol.symbol()));
        } catch (RuntimeException e) {
            log.info("{} isn't a supported listing: {}", symbol.symbol(), e.getMessage());
            return Optional.empty();
        }
    }
}
