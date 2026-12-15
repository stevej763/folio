package app.folio.ingest;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import app.folio.company.Company;
import app.folio.company.CompanyRepository;
import app.folio.config.AppProperties;
import app.folio.watchlist.WatchlistService;
import io.micrometer.core.instrument.Timer;

/**
 * Runs providers over the watchlist. Company providers keep a cursor per company, feed providers one
 * overall cursor, so each run asks only for what is new since the last success (with a little overlap
 * that dedup absorbs). Runs of the same provider never overlap: a second run waits for the first.
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);
    private static final Duration OVERLAP = Duration.ofHours(1);
    /** How long to leave a provider alone after it says "too many requests", unless it says otherwise. */
    private static final Duration RATE_LIMIT_PAUSE = Duration.ofHours(1);
    private static final int MAX_ERROR_LENGTH = 300;
    /** A URL's query string and fragment, which can hold an API key (Marketaux, Guardian). */
    private static final Pattern URL_QUERY = Pattern.compile("(https?://[^\\s\"'?#]*)[?#][^\\s\"']*");

    public enum Kind {
        COMPANY_NEWS,
        FEED_NEWS,
        FILINGS
    }

    private final Map<String, CompanyNewsProvider> companyNews = new LinkedHashMap<>();
    private final Map<String, FeedNewsProvider> feedNews = new LinkedHashMap<>();
    private final Map<String, FilingProvider> filings = new LinkedHashMap<>();
    private final ArticleStore articleStore;
    private final FilingStore filingStore;
    private final WatchlistService watchlist;
    private final CompanyRepository companies;
    private final ProviderCursorRepository cursors;
    private final TransactionTemplate tx;
    private final IngestMetrics metrics;
    private final Duration backfill;
    private final Duration filingBackfill;
    private final Map<String, Instant> pausedUntil = new ConcurrentHashMap<>();

    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final Map<String, RunSummary> lastRuns = new ConcurrentHashMap<>();

    public IngestService(List<CompanyNewsProvider> companyNewsProviders, List<FeedNewsProvider> feedNewsProviders,
                         List<FilingProvider> filingProviders, ArticleStore articleStore, FilingStore filingStore,
                         WatchlistService watchlist, CompanyRepository companies, ProviderCursorRepository cursors,
                         TransactionTemplate tx, IngestMetrics metrics, AppProperties props) {
        companyNewsProviders.forEach(p -> register(companyNews, p.name(), p));
        feedNewsProviders.forEach(p -> register(feedNews, p.name(), p));
        filingProviders.forEach(p -> register(filings, p.name(), p));
        this.articleStore = articleStore;
        this.filingStore = filingStore;
        this.watchlist = watchlist;
        this.companies = companies;
        this.cursors = cursors;
        this.tx = tx;
        this.metrics = metrics;
        this.backfill = Duration.ofDays(props.ingest().backfillDays());
        this.filingBackfill = Duration.ofDays(Math.max(props.ingest().backfillDays(), props.ingest().filingBackfillDays()));
        for (ProviderInfo p : providers()) {
            BooleanSupplier enabled = switch (p.kind()) {
                case COMPANY_NEWS -> this.companyNews.get(p.name())::isEnabled;
                case FEED_NEWS -> this.feedNews.get(p.name())::isEnabled;
                case FILINGS -> this.filings.get(p.name())::isEnabled;
            };
            metrics.register(p.name(), p.kind(), enabled, () -> isPaused(p.name()));
        }
    }

    public record RunSummary(String provider, Instant startedAt, Instant finishedAt, int targets,
                             int fetched, int created, int duplicates, int irrelevant, int blocked, int failures) {
    }

    public record ProviderInfo(String name, Kind kind, boolean enabled, Instant pausedUntil, RunSummary lastRun) {
    }

    public List<ProviderInfo> providers() {
        List<ProviderInfo> infos = new ArrayList<>();
        companyNews.values().forEach(p -> infos.add(info(p.name(), Kind.COMPANY_NEWS, p.isEnabled())));
        feedNews.values().forEach(p -> infos.add(info(p.name(), Kind.FEED_NEWS, p.isEnabled())));
        filings.values().forEach(p -> infos.add(info(p.name(), Kind.FILINGS, p.isEnabled())));
        return infos;
    }

    public void requireKnown(String provider) {
        if (!companyNews.containsKey(provider) && !feedNews.containsKey(provider) && !filings.containsKey(provider)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown provider: " + provider);
        }
    }

    /** Runs one provider over the whole watchlist. Returns empty if the provider is disabled. */
    public Optional<RunSummary> run(String provider) {
        requireKnown(provider);
        List<Company> tracked = watchlist.trackedCompanies();
        return withLock(provider, () -> {
            if (companyNews.containsKey(provider)) {
                return runCompanyNews(companyNews.get(provider), tracked, tracked);
            }
            if (feedNews.containsKey(provider)) {
                return runFeed(feedNews.get(provider), tracked);
            }
            return runFilings(filings.get(provider), tracked);
        });
    }

    /** Fetches recent news and filings for one newly added company from every company-level provider. */
    public void backfill(Long companyId) {
        companies.findById(companyId).ifPresent(company -> {
            List<Company> tracked = watchlist.trackedCompanies();
            companyNews.values().forEach(p -> withLock(p.name(), () -> runCompanyNews(p, List.of(company), tracked)));
            filings.values().forEach(p -> withLock(p.name(), () -> runFilings(p, List.of(company))));
        });
    }

    private Optional<RunSummary> runCompanyNews(CompanyNewsProvider provider, List<Company> targets, List<Company> tracked) {
        if (!provider.isEnabled()) {
            return Optional.empty();
        }
        Counter counter = new Counter(provider.name());
        for (Company company : targets) {
            if (!provider.supports(company) || isPaused(provider.name())) {
                continue;
            }
            counter.targets++;
            attempt(provider.name(), company.getId(), company.getSymbol(), backfill, counter,
                    since -> counter.add(articleStore.store(provider.fetch(company, since), tracked)));
        }
        return Optional.of(counter.finish());
    }

    private Optional<RunSummary> runFeed(FeedNewsProvider provider, List<Company> tracked) {
        if (!provider.isEnabled() || tracked.isEmpty() || isPaused(provider.name())) {
            return Optional.empty();
        }
        Counter counter = new Counter(provider.name());
        counter.targets = 1;
        attempt(provider.name(), null, "all", backfill, counter,
                since -> counter.add(articleStore.store(provider.fetchAll(since, tracked), tracked)));
        return Optional.of(counter.finish());
    }

    private Optional<RunSummary> runFilings(FilingProvider provider, List<Company> targets) {
        if (!provider.isEnabled()) {
            return Optional.empty();
        }
        Counter counter = new Counter(provider.name());
        for (Company company : targets) {
            if (!provider.supports(company) || isPaused(provider.name())) {
                continue;
            }
            counter.targets++;
            attempt(provider.name(), company.getId(), company.getSymbol(), filingBackfill, counter, since -> {
                var fetched = provider.fetch(company, since);
                counter.fetched += fetched.size();
                int created = filingStore.store(fetched);
                counter.created += created;
                counter.duplicates += fetched.size() - created;
            });
        }
        return Optional.of(counter.finish());
    }

    /**
     * Runs one fetch, recording success or failure on the cursor. A failure never stops the run, except
     * "429 Too Many Requests", which pauses the provider (for Retry-After, or an hour) so it is not hammered.
     */
    private void attempt(String provider, Long companyId, String label, Duration firstBackfill, Counter counter,
                         Consumer<Instant> work) {
        Instant since = since(provider, companyId, firstBackfill);
        Instant attemptAt = Instant.now();
        Timer.Sample sample = metrics.start();
        try {
            work.accept(since);
            metrics.fetch(provider, IngestMetrics.Outcome.SUCCESS, sample);
            updateCursor(provider, companyId, c -> c.recordSuccess(attemptAt));
        } catch (RuntimeException e) {
            counter.failures++;
            String message = describe(e);
            IngestMetrics.Outcome outcome = IngestMetrics.Outcome.ERROR;
            if (e instanceof HttpClientErrorException.TooManyRequests tooMany) {
                Instant until = Instant.now().plus(retryAfter(tooMany));
                pausedUntil.put(provider, until);
                outcome = IngestMetrics.Outcome.RATE_LIMITED;
                message = "Rate limited; paused until " + until;
            }
            metrics.fetch(provider, outcome, sample);
            log.warn("{} ingest failed for {}: {}", provider, label, message);
            String recorded = message;
            updateCursor(provider, companyId, c -> c.recordFailure(attemptAt, recorded));
        }
    }

    /** Lifts a rate-limit pause, e.g. when a run is started by hand. */
    public void resume(String provider) {
        pausedUntil.remove(provider);
    }

    private boolean isPaused(String provider) {
        Instant until = pausedUntil.get(provider);
        if (until == null) {
            return false;
        }
        if (Instant.now().isAfter(until)) {
            pausedUntil.remove(provider, until);
            return false;
        }
        return true;
    }

    private static Duration retryAfter(HttpClientErrorException e) {
        String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        if (header != null && header.matches("\\d{1,6}")) {
            return Duration.ofSeconds(Math.max(60, Long.parseLong(header)));
        }
        return RATE_LIMIT_PAUSE;
    }

    /**
     * A short, readable error: HTTP status for API failures (not the HTML error page), else the message.
     * Query strings are cut from any URL in it: I/O errors quote the request URL, and some providers take
     * their API key as a query parameter. The result is stored, shown on the Status page and logged.
     */
    static String describe(RuntimeException e) {
        String message = e instanceof RestClientResponseException http
                ? "HTTP " + http.getStatusCode().value() + " " + http.getStatusText()
                : e.getClass().getSimpleName() + ": " + withoutQueryStrings(e.getMessage());
        return message.length() > MAX_ERROR_LENGTH ? message.substring(0, MAX_ERROR_LENGTH) : message;
    }

    static String withoutQueryStrings(String message) {
        return message == null ? null : URL_QUERY.matcher(message).replaceAll("$1");
    }

    private Instant since(String provider, Long companyId, Duration firstBackfill) {
        return cursors.findByProviderAndCompanyId(provider, companyId)
                .map(ProviderCursor::getLastSuccessAt)
                .map(last -> last.minus(OVERLAP))
                .orElseGet(() -> Instant.now().minus(firstBackfill));
    }

    private void updateCursor(String provider, Long companyId, Consumer<ProviderCursor> change) {
        tx.executeWithoutResult(status -> {
            ProviderCursor cursor = cursors.findByProviderAndCompanyId(provider, companyId)
                    .orElseGet(() -> cursors.save(new ProviderCursor(provider, companyId)));
            change.accept(cursor);
        });
    }

    private Optional<RunSummary> withLock(String provider, java.util.function.Supplier<Optional<RunSummary>> work) {
        ReentrantLock lock = locks.computeIfAbsent(provider, k -> new ReentrantLock());
        lock.lock();
        try {
            Optional<RunSummary> summary = work.get();
            summary.ifPresent(s -> {
                lastRuns.put(provider, s);
                metrics.run(kindOf(provider), s);
                log.info("Ingest {}: {} new of {} fetched ({} duplicate, {} irrelevant, {} blocked, {} failed) across {} target(s)",
                        provider, s.created(), s.fetched(), s.duplicates(), s.irrelevant(), s.blocked(), s.failures(),
                        s.targets());
            });
            return summary;
        } finally {
            lock.unlock();
        }
    }

    private Kind kindOf(String provider) {
        if (filings.containsKey(provider)) {
            return Kind.FILINGS;
        }
        return feedNews.containsKey(provider) ? Kind.FEED_NEWS : Kind.COMPANY_NEWS;
    }

    private ProviderInfo info(String name, Kind kind, boolean enabled) {
        return new ProviderInfo(name, kind, enabled, isPaused(name) ? pausedUntil.get(name) : null, lastRuns.get(name));
    }

    private static <T> void register(Map<String, T> registry, String name, T provider) {
        if (registry.putIfAbsent(name, provider) != null) {
            throw new IllegalStateException("Duplicate provider name: " + name);
        }
    }

    private static final class Counter {
        final String provider;
        final Instant startedAt = Instant.now();
        int targets, fetched, created, duplicates, irrelevant, blocked, failures;

        Counter(String provider) {
            this.provider = provider;
        }

        void add(ArticleStore.Result r) {
            fetched += r.fetched();
            created += r.created();
            duplicates += r.duplicates();
            irrelevant += r.irrelevant();
            blocked += r.blocked();
        }

        RunSummary finish() {
            return new RunSummary(provider, startedAt, Instant.now(), targets, fetched, created, duplicates,
                    irrelevant, blocked, failures);
        }
    }
}
