package app.newstracker.market;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import app.newstracker.config.AppProperties;
import app.newstracker.config.AppProperties.IndexDef;
import app.newstracker.market.Symbols.ParsedSymbol;

/** Latest prices with a short cache, falling back across providers. */
@Service
public class QuoteService {

    private static final Logger log = LoggerFactory.getLogger(QuoteService.class);
    private static final Duration TTL = Duration.ofSeconds(60);

    private final List<QuoteProvider> providers;
    private final YahooQuoteProvider yahoo;
    private final List<IndexDef> indices;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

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
        return cached(symbol.symbol(), () -> {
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
        });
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
        if (hit != null && hit.at().plus(TTL).isAfter(Instant.now())) {
            return hit.quote();
        }
        Optional<Quote> fresh = loader.get();
        cache.put(key, new Cached(fresh, Instant.now()));
        return fresh;
    }
}
