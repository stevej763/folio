package app.folio.company;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * At startup, classifies companies stored before asset types were recorded. Best effort: one Yahoo
 * lookup each, and any that fail stay unclassified until the next start. Off with app.ingest.enabled=false.
 */
@Component
@ConditionalOnProperty(name = "app.ingest.enabled", havingValue = "true")
public class CompanyTypeBackfill {

    private static final Logger log = LoggerFactory.getLogger(CompanyTypeBackfill.class);

    private final CompanyRepository companies;
    private final CompanyService service;

    public CompanyTypeBackfill(CompanyRepository companies, CompanyService service) {
        this.companies = companies;
        this.service = service;
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void run() {
        var unclassified = companies.findByAssetTypeIsNull();
        if (unclassified.isEmpty()) {
            return;
        }
        int done = 0;
        for (Company company : unclassified) {
            try {
                if (service.classify(company.getId())) {
                    done++;
                }
            } catch (RuntimeException e) {
                log.warn("Couldn't classify {}: {}", company.getSymbol(), e.getMessage());
            }
        }
        log.info("Classified {} of {} companies as stock, ETF or fund", done, unclassified.size());
    }
}
