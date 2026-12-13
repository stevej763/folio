package app.newstracker.ingest;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.newstracker.filing.Filing;
import app.newstracker.filing.FilingRepository;

/** Saves filings that are not already stored (by source and external id) and announces them. */
@Service
public class FilingStore {

    private final FilingRepository filings;
    private final ApplicationEventPublisher events;

    public FilingStore(FilingRepository filings, ApplicationEventPublisher events) {
        this.filings = filings;
        this.events = events;
    }

    /** Returns how many were new. */
    @Transactional
    public int store(List<Filing> fetched) {
        if (fetched.isEmpty()) {
            return 0;
        }
        Map<Filing.Source, List<Filing>> bySource = fetched.stream().collect(Collectors.groupingBy(Filing::getSource));
        List<Filing> fresh = bySource.entrySet().stream().flatMap(e -> {
            Set<String> known = filings.findExistingExternalIds(e.getKey(),
                    e.getValue().stream().map(Filing::getExternalId).toList());
            return e.getValue().stream()
                    .filter(f -> !known.contains(f.getExternalId()))
                    .collect(Collectors.toMap(Filing::getExternalId, f -> f, (a, b) -> a))
                    .values().stream();
        }).toList();
        List<Filing> saved = filings.saveAll(fresh);
        if (!saved.isEmpty()) {
            // Delivered to listeners after commit (see @TransactionalEventListener).
            events.publishEvent(new FilingsIngested(saved.stream().map(Filing::getId).toList()));
        }
        return saved.size();
    }
}
