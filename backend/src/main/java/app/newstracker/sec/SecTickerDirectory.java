package app.newstracker.sec;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Ticker to CIK lookup from the SEC's company_tickers.json, cached and refreshed daily. */
@Component
public class SecTickerDirectory {

    private static final Logger log = LoggerFactory.getLogger(SecTickerDirectory.class);
    private static final Duration MAX_AGE = Duration.ofDays(1);

    private final SecClient sec;
    private Map<String, SecCompany> byTicker = Map.of();
    private Instant loadedAt = Instant.EPOCH;

    public SecTickerDirectory(SecClient sec) {
        this.sec = sec;
    }

    public Optional<SecCompany> lookup(String ticker) {
        Map<String, SecCompany> directory = directory();
        // SEC writes share classes with a dash (BRK-B); Finnhub and users often use a dot (BRK.B).
        String key = ticker.toUpperCase(Locale.ROOT).replace('.', '-');
        return Optional.ofNullable(directory.get(key));
    }

    private synchronized Map<String, SecCompany> directory() {
        if (Instant.now().isAfter(loadedAt.plus(MAX_AGE))) {
            try {
                Map<String, SecCompany> fresh = new HashMap<>();
                sec.companyTickers().values().forEach(e -> fresh.putIfAbsent(
                        e.ticker().toUpperCase(Locale.ROOT),
                        new SecCompany(String.format("%010d", e.cik()), e.ticker(), e.title())));
                byTicker = Map.copyOf(fresh);
                loadedAt = Instant.now();
                log.info("Loaded {} SEC tickers", byTicker.size());
            } catch (RuntimeException e) {
                // Keep serving the previous copy; retry on a later call.
                log.warn("Could not load SEC ticker directory: {}", e.getMessage());
            }
        }
        return byTicker;
    }

    public record SecCompany(String cik, String ticker, String title) {
    }
}
