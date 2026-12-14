package app.folio.market;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;

import app.folio.config.AppProperties;
import app.folio.config.AppProperties.IndexDef;
import app.folio.market.Symbols.ParsedSymbol;

/**
 * Latest prices with a short cache, falling back across providers. {@link #quote} waits for a price;
 * {@link #cachedQuote} answers from the cache at once and refreshes it in the background.
 */
@Service
public class QuoteService {

    private static final Logger log = LoggerFactory.getLogger(QuoteService.class);
    private static final Duration TTL = Duration.ofSeconds(60);

    private final List<QuoteProvider> providers;
    private final YahooQuoteProvider yahoo;
    private final List<IndexDef> indices;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
    /** One thread is enough: the Yahoo rate limit makes refreshes sequential anyway. */
    private final ExecutorService refresher = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "quote-refresh");
        t.setDaemon(true);
        return t;
    });

    public QuoteService(List<QuoteProvider> providers, YahooQuoteProvider yahoo, AppProperties props) {
        this.providers = providers;
        this.yahoo = yahoo;
        this.indices = props.market() == null || props.market().indices() == null ? List.of() : props.market().indices();
    }

    private record Cached(Optional<Quote> quote, Instant at) {
    }

    public record IndexQuote(String symbol, String label, Quote quote) {
    }

    public Optional<Quote> quote(ParsedSymbol symbol) {
        return cached(symbol.symbol(), () -> load(symbol));
    }

    /**
     * The last known price without waiting: a fresh one, an expired one while a newer one is fetched in
     * the background, or empty while the first one is fetched. See {@link #isPending}.
     */
    public Optional<Quote> cachedQuote(ParsedSymbol symbol) {
        Cached hit = cache.get(symbol.symbol());
        if (hit == null || !isFresh(hit)) {
            refreshInBackground(symbol);
        }
        return hit == null ? Optional.empty() : hit.quote();
    }

    /** True while a price has never been fetched for the symbol, or a background fetch is running. */
    public boolean isPending(ParsedSymbol symbol) {
        return !cache.containsKey(symbol.symbol()) || inFlight.contains(symbol.symbol());
    }

    private void refreshInBackground(ParsedSymbol symbol) {
        String key = symbol.symbol();
        if (!inFlight.add(key)) {
            return;
        }
        try {
            refresher.execute(() -> {
                try {
                    cache.put(key, new Cached(load(symbol), Instant.now()));
                } finally {
                    inFlight.remove(key);
                }
            });
        } catch (RuntimeException e) {
            inFlight.remove(key);
            log.warn("Could not queue quote refresh for {}: {}", key, e.getMessage());
        }
    }

    private Optional<Quote> load(ParsedSymbol symbol) {
        for (QuoteProvider provider : providers) {
            if (!provider.supports(symbol)) {
                continue;
            }
            try {
                Optional<Quote> quote = provider.quote(symbol);
                if (quote.isPresent()) {
                    return quote;
                }
            } catch (RuntimeException e) {
                log.warn("{} quote failed for {}: {}", provider.name(), symbol.symbol(), e.getMessage());
            }
        }
        return Optional.empty();
    }

    /** Quotes for several symbols; symbols that cannot be priced are left out. */
    public Map<String, Quote> quotes(List<ParsedSymbol> symbols) {
        Map<String, Quote> result = new LinkedHashMap<>();
        symbols.forEach(s -> quote(s).ifPresent(q -> result.put(s.symbol(), q)));
        return result;
    }

    /** FTSE 100/250, GBP/USD etc. for the dashboard strip. */
    public List<IndexQuote> indices() {
        return indices.stream()
                .map(def -> new IndexQuote(def.symbol(), def.label(), cached(def.symbol(), () -> {
                    try {
                        return yahoo.quoteRaw(def.symbol());
                    } catch (RuntimeException e) {
                        log.warn("Index quote failed for {}: {}", def.symbol(), e.getMessage());
                        return Optional.empty();
                    }
                }).orElse(null)))
                .toList();
    }

    private Optional<Quote> cached(String key, java.util.function.Supplier<Optional<Quote>> loader) {
        Cached hit = cache.get(key);
        if (hit != null && isFresh(hit)) {
            return hit.quote();
        }
        Optional<Quote> fresh = loader.get();
        cache.put(key, new Cached(fresh, Instant.now()));
        return fresh;
    }

    private static boolean isFresh(Cached hit) {
        return hit.at().plus(TTL).isAfter(Instant.now());
    }

    @PreDestroy
    void shutdown() {
        refresher.shutdownNow();
    }
}
