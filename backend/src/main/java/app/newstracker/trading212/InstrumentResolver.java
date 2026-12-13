package app.newstracker.trading212;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import app.newstracker.company.CompanyService;
import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.market.Symbols;
import app.newstracker.market.Symbols.ParsedSymbol;
import app.newstracker.trading212.Trading212Models.Instrument;

/**
 * Finds the company for a Trading 212 instrument and remembers the answer. The ticker is tried first,
 * then the ISIN via symbol search. Instruments with no supported listing are retried after
 * {@link #RETRY_UNMAPPED}, or on every forced sync.
 */
@Component
public class InstrumentResolver {

    private static final Logger log = LoggerFactory.getLogger(InstrumentResolver.class);
    static final Duration RETRY_UNMAPPED = Duration.ofHours(6);

    private final BrokerInstrumentRepository instruments;
    private final CompanyService companies;
    private final FinnhubClient finnhub;

    public InstrumentResolver(BrokerInstrumentRepository instruments, CompanyService companies,
                              FinnhubClient finnhub) {
        this.instruments = instruments;
        this.companies = companies;
        this.finnhub = finnhub;
    }

    /** The company id, creating the company the first time; empty when no supported listing is found. */
    public Optional<Long> resolve(Instrument instrument, boolean retryUnmapped, Instant now) {
        String ticker = instrument.ticker();
        BrokerInstrument known = instruments.findById(ticker).orElse(null);
        if (known != null && known.getCompanyId() != null) {
            return Optional.of(known.getCompanyId());
        }
        if (known != null && !retryUnmapped && known.getCheckedAt().isAfter(now.minus(RETRY_UNMAPPED))) {
            return Optional.empty();
        }

        Optional<Long> companyId = Trading212Symbols.toSymbol(ticker)
                .or(() -> byIsin(instrument.isin()))
                .flatMap(this::company);
        if (companyId.isEmpty()) {
            log.info("No supported listing for Trading 212 instrument {} ({}, {})", ticker, instrument.name(),
                    instrument.isin());
        }
        BrokerInstrument record = known == null ? new BrokerInstrument(ticker) : known;
        record.record(instrument.isin(), instrument.name(), instrument.currency(), companyId.orElse(null), now);
        instruments.save(record);
        return companyId;
    }

    private Optional<ParsedSymbol> byIsin(String isin) {
        if (isin == null || isin.isBlank() || !finnhub.isConfigured()) {
            return Optional.empty();
        }
        try {
            return finnhub.search(isin.strip()).stream()
                    .map(m -> Symbols.tryParse(m.symbol()))
                    .flatMap(Optional::stream)
                    .findFirst();
        } catch (RuntimeException e) {
            log.warn("ISIN search failed for {}: {}", isin, e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<Long> company(ParsedSymbol symbol) {
        try {
            return Optional.of(companies.getOrCreate(symbol.symbol()).getId());
        } catch (RuntimeException e) {
            log.warn("Could not add {} from Trading 212: {}", symbol.symbol(), e.getMessage());
            return Optional.empty();
        }
    }
}
