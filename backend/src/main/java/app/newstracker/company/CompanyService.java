package app.newstracker.company;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import app.newstracker.common.Tickers;
import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.finnhub.FinnhubModels.Profile;
import app.newstracker.finnhub.FinnhubModels.SymbolMatch;
import app.newstracker.sec.SecTickerDirectory;

@Service
public class CompanyService {

    private static final Set<String> SEARCHABLE_TYPES = Set.of("Common Stock", "ADR", "ETP", "REIT");
    private static final int MAX_SEARCH_RESULTS = 15;

    private final CompanyRepository companies;
    private final FinnhubClient finnhub;
    private final SecTickerDirectory secDirectory;

    public CompanyService(CompanyRepository companies, FinnhubClient finnhub, SecTickerDirectory secDirectory) {
        this.companies = companies;
        this.finnhub = finnhub;
        this.secDirectory = secDirectory;
    }

    public List<SymbolMatch> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        return finnhub.search(query.trim()).stream()
                .filter(m -> SEARCHABLE_TYPES.contains(m.type()))
                .limit(MAX_SEARCH_RESULTS)
                .toList();
    }

    @Transactional(readOnly = true)
    public Company get(String rawTicker) {
        String ticker = Tickers.normalize(rawTicker);
        return companies.findByTicker(ticker)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown company: " + ticker));
    }

    /** Returns the stored company, creating it from Finnhub + SEC data the first time it is seen. */
    @Transactional
    public Company getOrCreate(String rawTicker) {
        String ticker = Tickers.normalize(rawTicker);
        return companies.findByTicker(ticker).orElseGet(() -> create(ticker));
    }

    @Transactional
    public Company updateAliases(String rawTicker, List<String> aliases) {
        Company company = get(rawTicker);
        company.setAliases(aliases.stream().map(String::trim).filter(a -> !a.isEmpty()).distinct().toList());
        return company;
    }

    private Company create(String ticker) {
        Profile profile = finnhub.profile(ticker)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown ticker: " + ticker));
        Company company = new Company(ticker, profile.name());
        company.setExchange(profile.exchange());
        company.setIndustry(profile.finnhubIndustry());
        company.setLogoUrl(profile.logo() == null || profile.logo().isBlank() ? null : profile.logo());
        company.setAliases(CompanyNames.aliasesFor(profile.name()));
        secDirectory.lookup(ticker).ifPresent(sec -> company.setCik(sec.cik()));
        return companies.save(company);
    }
}
