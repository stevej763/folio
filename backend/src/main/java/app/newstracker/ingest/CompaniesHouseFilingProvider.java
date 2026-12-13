package app.newstracker.ingest;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.companieshouse.ChFilingTitles;
import app.newstracker.companieshouse.CompaniesHouseClient;
import app.newstracker.companieshouse.CompaniesHouseClient.FilingItem;
import app.newstracker.config.AppProperties;
import app.newstracker.filing.Filing;
import app.newstracker.market.Market;

/** Companies House filing history (accounts, director changes, charges) for UK-registered companies. */
@Component
public class CompaniesHouseFilingProvider implements FilingProvider {

    private static final int PAGE = 50;

    private final CompaniesHouseClient companiesHouse;
    private final String documentBaseUrl;

    public CompaniesHouseFilingProvider(CompaniesHouseClient companiesHouse, AppProperties props) {
        this.companiesHouse = companiesHouse;
        this.documentBaseUrl = props.providers().companiesHouse().documentBaseUrl();
    }

    @Override
    public String name() {
        return "companies-house";
    }

    @Override
    public boolean isEnabled() {
        return companiesHouse.isConfigured();
    }

    @Override
    public boolean supports(Company company) {
        return company.getMarket() == Market.UK && company.getCompaniesHouseNumber() != null;
    }

    @Override
    public List<Filing> fetch(Company company, Instant since) {
        String number = company.getCompaniesHouseNumber();
        // Filing history has day granularity, so compare by date.
        var sinceDate = since.atZone(ZoneOffset.UTC).toLocalDate();
        return companiesHouse.filingHistory(number, PAGE).stream()
                .filter(item -> item.transactionId() != null && item.date() != null && !item.date().isBefore(sinceDate))
                .map(item -> new Filing(company.getId(), Filing.Source.COMPANIES_HOUSE, item.transactionId(),
                        item.type() == null ? "?" : item.type(), category(item), ChFilingTitles.title(item),
                        documentUrl(number, item), item.date().atStartOfDay(ZoneOffset.UTC).toInstant(),
                        ChFilingTitles.isNoisy(item)))
                .toList();
    }

    private String documentUrl(String number, FilingItem item) {
        String base = documentBaseUrl + "/company/" + number + "/filing-history";
        return item.links() != null && item.links().containsKey("document_metadata")
                ? base + "/" + item.transactionId() + "/document?format=pdf"
                : base;
    }

    private static String category(FilingItem item) {
        if (item.category() == null) {
            return null;
        }
        String c = item.category().replace('-', ' ');
        return c.substring(0, 1).toUpperCase(Locale.ROOT) + c.substring(1);
    }
}
