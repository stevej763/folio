package app.newstracker.ingest;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.filing.Filing;
import app.newstracker.sec.SecClient;
import app.newstracker.sec.SecClient.RecentFilings;
import app.newstracker.sec.SecClient.Submissions;
import app.newstracker.sec.SecForms;

/** SEC EDGAR filings (8-K, 10-Q, Form 4, ...) for US companies. */
@Component
public class SecFilingProvider implements FilingProvider {

    private final SecClient sec;

    public SecFilingProvider(SecClient sec) {
        this.sec = sec;
    }

    @Override
    public String name() {
        return "sec";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public boolean supports(Company company) {
        return company.getCik() != null;
    }

    @Override
    public List<Filing> fetch(Company company, Instant since) {
        Submissions submissions = sec.submissions(company.getCik());
        if (submissions == null || submissions.filings() == null || submissions.filings().recent() == null) {
            return List.of();
        }
        RecentFilings recent = submissions.filings().recent();
        long cikNumber = Long.parseLong(company.getCik());

        List<Filing> result = new ArrayList<>();
        for (int i = 0; i < recent.accessionNumber().size(); i++) {
            String form = recent.form().get(i);
            if (!SecForms.isTracked(form)) {
                continue;
            }
            Instant filedAt = filedAt(at(recent.acceptanceDateTime(), i), recent.filingDate().get(i));
            if (filedAt.isBefore(since)) {
                continue;
            }
            String accession = recent.accessionNumber().get(i);
            String url = "https://www.sec.gov/Archives/edgar/data/%d/%s/%s".formatted(
                    cikNumber, accession.replace("-", ""), recent.primaryDocument().get(i));
            result.add(new Filing(company.getId(), Filing.Source.SEC, accession, form, SecForms.category(form),
                    SecForms.title(form, at(recent.items(), i)), url, filedAt, SecForms.isNoisy(form)));
        }
        return result;
    }

    private static Instant filedAt(String acceptance, String filingDate) {
        if (acceptance != null) {
            try {
                return Instant.parse(acceptance);
            } catch (DateTimeParseException e) {
                // fall through to the filing date
            }
        }
        return LocalDate.parse(filingDate).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static String at(List<String> values, int i) {
        return values == null || i >= values.size() ? null : values.get(i);
    }
}
