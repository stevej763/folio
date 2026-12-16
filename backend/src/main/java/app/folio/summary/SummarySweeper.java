package app.folio.summary;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionalEventListener;

import app.folio.ai.AiSettings;
import app.folio.config.AppProperties;
import app.folio.filing.Filing;
import app.folio.ingest.FilingsIngested;

/**
 * Queues new RNS filings and works through the queue: newest first, four at a time, within the daily caps.
 * A failure here never reaches ingest or the feed; the filing just has no summary.
 */
@Service
public class SummarySweeper {

    private static final Logger log = LoggerFactory.getLogger(SummarySweeper.class);
    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final int PARALLEL = 4;
    private static final int MAX_ERROR_CHARS = 300;

    private final SummaryJobs jobs;
    private final ClaudeClient claude;
    private final AppProperties.Claude config;
    private final SummaryMetrics metrics;
    private final AiSettings settings;
    private final Map<Filing.Source, FilingTextSource> sources;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean requested = new AtomicBoolean();

    private Executor executor;
    private Clock clock = Clock.systemUTC();
    private volatile Instant pausedUntil;
    private LocalDate capLogged;

    public SummarySweeper(SummaryJobs jobs, ClaudeClient claude, AppProperties props,
                          SummaryMetrics metrics, AiSettings settings, List<FilingTextSource> sources,
                          @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.jobs = jobs;
        this.claude = claude;
        this.settings = settings;
        this.config = props.claude();
        this.sources = sources.stream().collect(Collectors.toMap(FilingTextSource::source, Function.identity()));
        this.executor = executor;
        this.metrics = metrics;
        metrics.register(config.model(), config.dailyTokenCap(), () -> jobs.usageSince(startOfToday()),
                () -> pausedUntil() != null);
    }

    /** For tests: where {@link #nudge} runs, and what time it is. Also forgets any pause. */
    void use(Executor executor, Clock clock) {
        this.executor = executor;
        this.clock = clock;
        this.pausedUntil = null;
        this.capLogged = null;
    }

    boolean active() {
        return claude.configured() && settings.get().filingSummaries();
    }

    /** When summarising resumes after running out of credit, or null. */
    Instant pausedUntil() {
        Instant until = pausedUntil;
        return until != null && until.isAfter(clock.instant()) ? until : null;
    }

    Instant startOfToday() {
        return LocalDate.now(clock.withZone(LONDON)).atStartOfDay(LONDON).toInstant();
    }

    @TransactionalEventListener(fallbackExecution = true)
    void onFilings(FilingsIngested event) {
        try {
            if (jobs.queue(event.filingIds(), oldest(), clock.instant()) > 0) {
                nudge();
            }
        } catch (RuntimeException e) {
            log.warn("Could not queue filings for summaries", e);
        }
    }

    @EventListener
    void onSettings(AiSettings.Changed event) {
        nudge();
    }

    /** Sweeps in the background, if summaries are on. */
    void nudge() {
        if (active()) {
            executor.execute(this::sweep);
        }
    }

    /** Works through the queue. Only one sweep runs at a time; a call during one makes it go round again. */
    void sweep() {
        requested.set(true);
        while (requested.get() && running.compareAndSet(false, true)) {
            try {
                requested.set(false);
                drain();
            } finally {
                running.set(false);
            }
        }
    }

    private Instant oldest() {
        return clock.instant().minus(Duration.ofDays(config.backfillDays()));
    }

    private void drain() {
        if (!active() || pausedUntil() != null) {
            return;
        }
        // Also picks up recent filings stored before summaries were switched on.
        jobs.queue(null, oldest(), clock.instant());
        // Read once, so a job that fails waits for the next sweep before its retry.
        List<SummaryJobs.Job> due = jobs.due(oldest(), 1000);
        try (ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor()) {
            int next = 0;
            while (next < due.size() && pausedUntil() == null && active()) {
                SummaryJobs.Usage used = jobs.usageSince(startOfToday());
                int room = config.dailyItemCap() - used.items();
                if (room <= 0 || used.inputTokens() + used.outputTokens() >= config.dailyTokenCap()) {
                    logCapOnce();
                    return;
                }
                List<SummaryJobs.Job> batch = due.subList(next, Math.min(due.size(), next + Math.min(PARALLEL, room)));
                next += batch.size();
                batch.stream().map(job -> workers.submit(() -> summarise(job))).toList().forEach(SummarySweeper::await);
            }
        }
    }

    private static void await(Future<?> task) {
        try {
            task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            log.warn("Summary task failed", e.getCause());
        }
    }

    private void logCapOnce() {
        LocalDate today = LocalDate.now(clock.withZone(LONDON));
        if (!today.equals(capLogged)) {
            capLogged = today;
            log.info("Daily summary cap reached; the rest wait until tomorrow");
        }
    }

    private void summarise(SummaryJobs.Job job) {
        try {
            FilingTextSource source = sources.get(job.source());
            var text = source.text(job.url());
            if (text.isEmpty()) {
                jobs.skipped(job.filingId(), "No text to summarise", 0, 0, clock.instant());
                metrics.job("skipped");
                return;
            }
            String body = text.get().substring(0, Math.min(text.get().length(), config.maxInputChars()));
            ClaudeClient.Reply reply = ask(SummaryPrompt.user(job.company(), job.type(), job.title(), body));
            String why = unusable(reply);
            if (why != null) {
                jobs.skipped(job.filingId(), why, reply.inputTokens(), reply.outputTokens(), clock.instant());
                metrics.job("skipped");
            } else {
                jobs.done(job.filingId(), reply, SummaryPrompt.VERSION, clock.instant());
                metrics.job("done");
            }
        } catch (ClaudeClient.NoCreditException e) {
            // Not this filing's fault: leave its job as it is and try again tomorrow.
            pausedUntil = LocalDate.now(clock.withZone(LONDON)).plusDays(1).atStartOfDay(LONDON).toInstant();
            log.warn("{}; summaries are paused until tomorrow", e.getMessage());
        } catch (RuntimeException e) {
            String error = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn("Could not summarise filing {}: {}", job.filingId(), e.getClass().getSimpleName());
            jobs.failed(job.filingId(), error.substring(0, Math.min(error.length(), MAX_ERROR_CHARS)),
                    clock.instant());
            metrics.job("failed");
        }
    }

    private ClaudeClient.Reply ask(String user) {
        var sample = metrics.start();
        boolean succeeded = false;
        try {
            ClaudeClient.Reply reply = claude.complete(SummaryPrompt.SYSTEM, user);
            succeeded = true;
            metrics.tokens(reply);
            return reply;
        } finally {
            metrics.request(sample, succeeded);
        }
    }

    /** Why a reply shouldn't be shown, or null if it should. */
    private static String unusable(ClaudeClient.Reply reply) {
        return switch (reply.stop()) {
            case REFUSAL -> "The model declined";
            case MAX_TOKENS -> "The reply was cut off";
            case COMPLETE -> reply.text().isBlank() || reply.text().startsWith(SummaryPrompt.INSUFFICIENT)
                    ? "Not enough in the text" : null;
        };
    }
}
