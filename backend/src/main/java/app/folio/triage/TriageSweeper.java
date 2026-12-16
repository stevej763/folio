package app.folio.triage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.folio.ai.AiSettings;
import app.folio.config.AppProperties;
import app.folio.summary.ClaudeClient;

/**
 * Judges new articles against each company and groups reports of the same story, a company at a time.
 * Near-identical headlines are grouped for free; the rest go to Claude in batches, within a daily token cap.
 * A failure here never reaches ingest or the feed; the article is just left unjudged and ungrouped.
 */
@Service
public class TriageSweeper {

    private static final Logger log = LoggerFactory.getLogger(TriageSweeper.class);
    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    static final int BATCH = 20;
    private static final int MAX_STORIES = 30;
    /** A story takes new reports for this long. */
    static final Duration STORY_WINDOW = Duration.ofHours(48);
    /** Room for a full batch: each article's answer is about 30 tokens. */
    private static final int MAX_REPLY_TOKENS = 1500;
    private static final int MAX_ERROR_CHARS = 300;

    private final TriageStore store;
    private final ClaudeClient claude;
    private final AppProperties.Claude config;
    private final TriageMetrics metrics;
    private final ApplicationEventPublisher events;
    private final AiSettings settings;
    private final AtomicBoolean running = new AtomicBoolean();

    private Clock clock = Clock.systemUTC();
    private volatile Instant pausedUntil;
    private LocalDate capLogged;

    TriageSweeper(TriageStore store, ClaudeClient claude, AppProperties props, TriageMetrics metrics,
                  ApplicationEventPublisher events, AiSettings settings) {
        this.store = store;
        this.claude = claude;
        this.config = props.claude();
        this.metrics = metrics;
        this.events = events;
        this.settings = settings;
        metrics.register(config.triage().dailyTokenCap(), () -> store.pendingCount(oldest()), () -> {
            TriageStore.Usage used = store.usageSince(startOfToday());
            return used.inputTokens() + used.outputTokens();
        }, () -> pausedUntil() != null);
    }

    /** For tests: what time it is. Also forgets any pause. */
    void use(Clock clock) {
        this.clock = clock;
        this.pausedUntil = null;
        this.capLogged = null;
    }

    boolean active() {
        return claude.configured() && settings.get().newsTriage();
    }

    /** When triage resumes after running out of credit, or null. */
    Instant pausedUntil() {
        Instant until = pausedUntil;
        return until != null && until.isAfter(clock.instant()) ? until : null;
    }

    Instant startOfToday() {
        return LocalDate.now(clock.withZone(LONDON)).atStartOfDay(LONDON).toInstant();
    }

    Instant oldest() {
        return clock.instant().minus(Duration.ofDays(config.triage().backfillDays()));
    }

    /** Which article links are still to be judged: recent and strong enough, with attempts left. */
    public record Waiting(Instant since, float minMatch, int maxAttempts) {
    }

    /** Empty when triage is off, so nothing is waiting. */
    public Optional<Waiting> waiting() {
        return active() ? Optional.of(new Waiting(oldest(), TriageStore.MIN_MATCH, TriageStore.MAX_ATTEMPTS))
                : Optional.empty();
    }

    /** Works through the queue. Only one sweep runs at a time. */
    void sweep() {
        if (!active() || pausedUntil() != null || !running.compareAndSet(false, true)) {
            return;
        }
        Set<Long> judged = new LinkedHashSet<>();
        try {
            for (TriageStore.Company company : store.companiesWithPending(oldest())) {
                if (!triage(company, judged)) {
                    break;
                }
            }
        } finally {
            running.set(false);
            if (!judged.isEmpty()) {
                events.publishEvent(new ArticlesTriaged(List.copyOf(judged)));
            }
        }
    }

    /** False when nothing more can be sent today. */
    private boolean triage(TriageStore.Company company, Set<Long> judged) {
        List<TriageStore.Pending> pending = store.pending(company.id(), oldest());
        if (pending.isEmpty()) {
            return true;
        }
        List<TriageStore.Story> stories = new ArrayList<>(
                store.stories(company.id(), pending.getFirst().publishedAt().minus(STORY_WINDOW)));

        // Free first: near-identical headlines take a known story's verdict, or wait for their twin's.
        Map<TriageStore.Pending, List<TriageStore.Pending>> toAsk = new LinkedHashMap<>();
        for (TriageStore.Pending article : pending) {
            TriageStore.Story known = stories.stream()
                    .filter(s -> near(s.publishedAt(), article.publishedAt())
                            && HeadlineMatcher.sameStory(s.title(), article.title()))
                    .findFirst().orElse(null);
            if (known != null) {
                save(company, article, known.relevance(), known.storyId(), judged);
                metrics.articles("matched", 1);
                continue;
            }
            toAsk.keySet().stream()
                    .filter(first -> near(first.publishedAt(), article.publishedAt())
                            && HeadlineMatcher.sameStory(first.title(), article.title()))
                    .findFirst()
                    .ifPresentOrElse(first -> toAsk.get(first).add(article),
                            () -> toAsk.put(article, new ArrayList<>()));
        }

        List<TriageStore.Pending> asking = List.copyOf(toAsk.keySet());
        for (int from = 0; from < asking.size(); from += BATCH) {
            if (capReached() || pausedUntil() != null || !active()) {
                return false;
            }
            List<TriageStore.Pending> batch = asking.subList(from, Math.min(asking.size(), from + BATCH));
            ask(company, batch, toAsk, stories, judged);
        }
        return pausedUntil() == null;
    }

    private void ask(TriageStore.Company company, List<TriageStore.Pending> batch,
                     Map<TriageStore.Pending, List<TriageStore.Pending>> twins, List<TriageStore.Story> stories,
                     Set<Long> judged) {
        List<TriageStore.Story> recent = List.copyOf(
                stories.subList(Math.max(0, stories.size() - MAX_STORIES), stories.size()));
        var sample = metrics.start();
        ClaudeClient.Reply reply;
        try {
            reply = claude.completeJson(TriagePrompt.SYSTEM, TriagePrompt.user(company, recent, batch),
                    MAX_REPLY_TOKENS, TriagePrompt.SCHEMA);
            metrics.request(sample, true);
        } catch (ClaudeClient.NoCreditException e) {
            metrics.request(sample, false);
            // Not these articles' fault: leave them queued and try again tomorrow.
            pausedUntil = LocalDate.now(clock.withZone(LONDON)).plusDays(1).atStartOfDay(LONDON).toInstant();
            log.warn("{}; news triage is paused until tomorrow", e.getMessage());
            return;
        } catch (RuntimeException e) {
            metrics.request(sample, false);
            String error = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn("Could not triage news for {}: {}", company.symbol(), e.getClass().getSimpleName());
            store.called(clock.instant(), batch.size(), 0, 0, config.model(),
                    error.substring(0, Math.min(error.length(), MAX_ERROR_CHARS)));
            failed(company, batch, twins);
            return;
        }
        metrics.tokens(reply);
        Map<String, JsonNode> answers = answers(reply);
        store.called(clock.instant(), batch.size(), reply.inputTokens(), reply.outputTokens(), reply.model(),
                answers.isEmpty() ? "Unusable reply (" + reply.stop() + ")" : null);

        Map<String, Long> storyOf = new LinkedHashMap<>();
        Map<String, Instant> startOf = new LinkedHashMap<>();
        for (int i = 0; i < recent.size(); i++) {
            storyOf.put("S" + (i + 1), recent.get(i).storyId());
            startOf.put("S" + (i + 1), recent.get(i).publishedAt());
        }
        for (int i = 0; i < batch.size(); i++) {
            TriageStore.Pending article = batch.get(i);
            String id = "A" + (i + 1);
            JsonNode answer = answers.get(id);
            AiRelevance relevance = answer == null ? null : relevance(answer);
            if (relevance == null) {
                failed(company, List.of(article), twins);
                continue;
            }
            // Only a recent story or an earlier article in this batch counts; anything else starts its own.
            String ref = answer.path("story").asString("").strip().toUpperCase(Locale.ROOT);
            Long known = storyOf.get(ref);
            boolean joins = known != null && near(startOf.get(ref), article.publishedAt());
            // A story it already has stands, so its twins must join that one.
            long storyId = article.storyId() != null ? article.storyId() : joins ? known : article.articleId();
            storyOf.put(id, storyId);
            startOf.put(id, joins ? startOf.get(ref) : article.publishedAt());
            if (!joins) {
                stories.add(new TriageStore.Story(storyId, article.title(), article.publishedAt(), relevance));
            }
            save(company, article, relevance, storyId, judged);
            twins.get(article).forEach(twin -> save(company, twin, relevance, storyId, judged));
            metrics.articles("judged", 1);
            metrics.articles("matched", twins.get(article).size());
        }
    }

    private void save(TriageStore.Company company, TriageStore.Pending article, AiRelevance relevance, long storyId,
                      Set<Long> judged) {
        store.judged(company.id(), article.articleId(), relevance, storyId, clock.instant());
        judged.add(article.articleId());
    }

    private void failed(TriageStore.Company company, List<TriageStore.Pending> articles,
                        Map<TriageStore.Pending, List<TriageStore.Pending>> twins) {
        List<Long> ids = new ArrayList<>();
        articles.forEach(a -> {
            ids.add(a.articleId());
            twins.get(a).forEach(twin -> ids.add(twin.articleId()));
        });
        store.failed(company.id(), ids);
        metrics.articles("failed", ids.size());
    }

    /** The reply's answers by article id; empty if it can't be used. */
    private static Map<String, JsonNode> answers(ClaudeClient.Reply reply) {
        Map<String, JsonNode> answers = new LinkedHashMap<>();
        if (reply.stop() != ClaudeClient.Stop.COMPLETE) {
            return answers;
        }
        try {
            JsonMapper.shared().readTree(reply.text()).path("articles").forEach(
                    a -> answers.put(a.path("id").asString("").strip().toUpperCase(Locale.ROOT), a));
        } catch (JacksonException e) {
            log.warn("The triage reply was not JSON");
        }
        return answers;
    }

    /** Structured outputs don't promise the capitalisation of enum values. */
    private static AiRelevance relevance(JsonNode answer) {
        try {
            return AiRelevance.valueOf(answer.path("relevance").asString("").strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean near(Instant a, Instant b) {
        return Duration.between(a, b).abs().compareTo(STORY_WINDOW) <= 0;
    }

    private boolean capReached() {
        TriageStore.Usage used = store.usageSince(startOfToday());
        if (used.inputTokens() + used.outputTokens() < config.triage().dailyTokenCap()) {
            return false;
        }
        LocalDate today = LocalDate.now(clock.withZone(LONDON));
        if (!today.equals(capLogged)) {
            capLogged = today;
            log.info("Daily news triage cap reached; the rest wait until tomorrow");
        }
        return true;
    }
}
