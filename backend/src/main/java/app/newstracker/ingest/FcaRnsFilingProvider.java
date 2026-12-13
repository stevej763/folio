package app.newstracker.ingest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.config.AppProperties;
import app.newstracker.fca.FcaNsmClient;
import app.newstracker.fca.FcaNsmClient.Announcement;
import app.newstracker.fca.RnsTypes;
import app.newstracker.filing.Filing;

/** RNS and other regulatory announcements from the FCA National Storage Mechanism, by LEI. */
@Component
public class FcaRnsFilingProvider implements FilingProvider {

    private final FcaNsmClient nsm;
    private final String artefactsBaseUrl;
    private final int pageSize;
    private final int maxPages;

    public FcaRnsFilingProvider(FcaNsmClient nsm, AppProperties props) {
        this.nsm = nsm;
        var cfg = props.providers().fca();
        this.artefactsBaseUrl = cfg.artefactsBaseUrl();
        this.pageSize = cfg.pageSize();
        this.maxPages = cfg.maxPages();
    }

    @Override
    public String name() {
        return "fca-rns";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public boolean supports(Company company) {
        return company.getLei() != null;
    }

    /** Pages newest-first until it reaches announcements older than {@code since}. */
    @Override
    public List<Filing> fetch(Company company, Instant since) {
        List<Filing> result = new ArrayList<>();
        for (int page = 0; page < maxPages; page++) {
            List<Announcement> batch = nsm.byLei(company.getLei(), page * pageSize, pageSize);
            for (Announcement a : batch) {
                if (a.publicationDate() == null || a.publicationDate().isBefore(since)) {
                    return result;
                }
                if (a.disclosureId() == null || a.downloadLink() == null) {
                    continue;
                }
                String type = a.type() == null ? "Announcement" : a.type();
                String title = a.headline() == null || a.headline().isBlank() ? type : a.headline().trim();
                result.add(new Filing(company.getId(), Filing.Source.FCA_NSM, a.disclosureId(), type,
                        a.categoryGroup(), title, artefactsBaseUrl + a.downloadLink(), a.publicationDate(),
                        RnsTypes.isNoisy(type)));
            }
            if (batch.size() < pageSize) {
                break;
            }
        }
        return result;
    }
}
