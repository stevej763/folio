package app.newstracker.company;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.gleif.LeiResolver;
import app.newstracker.market.Currencies;
import app.newstracker.market.ExchangeCodes;
import app.newstracker.market.Market;
import app.newstracker.market.Symbols;
import app.newstracker.market.Symbols.ParsedSymbol;
import app.newstracker.sec.SecTickerDirectory;
import app.newstracker.yahoo.YahooClient;
import app.newstracker.yahoo.YahooClient.ChartMeta;

@Service
public class CompanyService {

    private static final Logger log = LoggerFactory.getLogger(CompanyService.class);

    private static final Set<String> SEARCHABLE_TYPES = Set.of("Common Stock", "ADR", "ETP", "REIT");
    private static final Set<String> SUPPORTED_INSTRUMENTS = Set.of("EQUITY", "ETF");
    private static final int MAX_SEARCH_RESULTS = 15;

    private static final Pattern LEI = Pattern.compile("[A-Z0-9]{18}[0-9]{2}");
    private static final Pattern COMPANY_NUMBER = Pattern.compile("[A-Z]{2}[0-9]{6}|[0-9]{1,8}");
    private static final Pattern CIK = Pattern.compile("[0-9]{1,10}");

    private final CompanyRepository companies;
    private final YahooClient yahoo;
    private final FinnhubClient finnhub;
    private final SecTickerDirectory secDirectory;
    private final LeiResolver leiResolver;

    public CompanyService(CompanyRepository companies, YahooClient yahoo, FinnhubClient finnhub,
                          SecTickerDirectory secDirectory, LeiResolver leiResolver) {
        this.companies = companies;
        this.yahoo = yahoo;
        this.finnhub = finnhub;
        this.secDirectory = secDirectory;
        this.leiResolver = leiResolver;
    }

    public record SearchResult(String symbol, String name, Market market, String type) {
    }

    /** Symbol search across London and US listings, London first. */
    public List<SearchResult> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        Map<String, SearchResult> results = new LinkedHashMap<>();
        finnhub.search(query.trim()).stream()
                .filter(m -> SEARCHABLE_TYPES.contains(m.type()))
                .forEach(m -> Symbols.tryParse(m.symbol()).ifPresent(s ->
                        results.putIfAbsent(s.symbol(), new SearchResult(s.symbol(), m.description(), s.market(), m.type()))));
        return results.values().stream()
                .sorted(Comparator.comparing(r -> r.market().ordinal()))
                .limit(MAX_SEARCH_RESULTS)
                .toList();
    }

    @Transactional(readOnly = true)
    public Company get(String rawSymbol) {
        ParsedSymbol symbol = Symbols.parse(rawSymbol);
        return companies.findBySymbol(symbol.symbol())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown company: " + symbol.symbol()));
    }

    /** Returns the stored company, creating it from Yahoo (plus registry lookups) the first time it is seen. */
    @Transactional
    public Company getOrCreate(String rawSymbol) {
        ParsedSymbol symbol = Symbols.parse(rawSymbol);
        return companies.findBySymbol(symbol.symbol()).orElseGet(() -> create(symbol));
    }

    @Transactional
    public Company updateAliases(String rawSymbol, List<String> aliases) {
        Company company = get(rawSymbol);
        company.setAliases(aliases.stream().map(String::trim).filter(a -> !a.isEmpty()).distinct().toList());
        return company;
    }

    /** Sets registry identifiers by hand when automatic matching got them wrong or found none. */
    @Transactional
    public Company updateIdentifiers(String rawSymbol, String lei, String companiesHouseNumber, String cik) {
        Company company = get(rawSymbol);
        company.setLei(validated(lei, LEI, "LEI"));
        String number = validated(companiesHouseNumber, COMPANY_NUMBER, "Companies House number");
        company.setCompaniesHouseNumber(number == null || !Character.isDigit(number.charAt(0)) ? number
                : String.format("%8s", number).replace(' ', '0'));
        String validCik = validated(cik, CIK, "CIK");
        company.setCik(validCik == null ? null : String.format("%10s", validCik).replace(' ', '0'));
        return company;
    }

    private Company create(ParsedSymbol symbol) {
        ChartMeta meta = yahoo.chart(symbol.symbol())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown symbol: " + symbol.symbol()));
        if (meta.instrumentType() != null && !SUPPORTED_INSTRUMENTS.contains(meta.instrumentType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    symbol.symbol() + " is a " + meta.instrumentType() + ", not a share or ETF");
        }
        String name = meta.displayName() == null ? symbol.symbol() : meta.displayName();
        String currency = Currencies.normalize(meta.currency());
        Company company = new Company(symbol, name, currency == null ? symbol.market().defaultCurrency() : currency);
        company.setExchangeName(meta.fullExchangeName());
        String mic = ExchangeCodes.micForYahoo(meta.exchangeName());
        if (mic != null) {
            company.setExchangeMic(mic);
        }
        company.setAliases(CompanyNames.aliasesFor(name));

        switch (symbol.market()) {
            case UK -> enrichUk(company);
            case US -> enrichUs(company, symbol);
        }
        return companies.save(company);
    }

    /** LEI (for RNS lookups) and Companies House number, from GLEIF. Best effort. */
    private void enrichUk(Company company) {
        try {
            leiResolver.resolve(company.getName(), "GB").ifPresentOrElse(record -> {
                company.setLei(record.lei());
                company.setCompaniesHouseNumber(record.registeredAs());
            }, () -> log.info("No LEI found for {} ({})", company.getSymbol(), company.getName()));
        } catch (RuntimeException e) {
            log.warn("LEI lookup failed for {}: {}", company.getSymbol(), e.getMessage());
        }
    }

    /** Industry and logo from Finnhub, CIK from the SEC. Best effort. */
    private void enrichUs(Company company, ParsedSymbol symbol) {
        if (finnhub.isConfigured()) {
            try {
                finnhub.profile(Symbols.forFinnhub(symbol)).ifPresent(p -> {
                    company.setIndustry(p.finnhubIndustry());
                    company.setLogoUrl(p.logo() == null || p.logo().isBlank() ? null : p.logo());
                });
            } catch (RuntimeException e) {
                log.warn("Finnhub profile failed for {}: {}", company.getSymbol(), e.getMessage());
            }
        }
        try {
            secDirectory.lookup(symbol.base()).ifPresent(sec -> company.setCik(sec.cik()));
        } catch (RuntimeException e) {
            log.warn("SEC lookup failed for {}: {}", company.getSymbol(), e.getMessage());
        }
    }

    private static String validated(String value, Pattern pattern, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!pattern.matcher(v).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + label + ": " + value);
        }
        return v;
    }
}
