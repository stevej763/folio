package app.folio.email;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import app.folio.config.AppProperties;
import app.folio.history.PortfolioSnapshotService;
import app.folio.summary.ClaudeClient;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the emails' "What happened" paragraph with Claude, from the filings and headlines for the companies
 * held. One request per email. Anything going wrong swaps the paragraph for a line saying so: the email still goes.
 */
@Service
public class WhatHappenedService {

    static final int MAX_PER_COMPANY = 6;
    static final int MAX_ITEMS = 40;
    /**
     * Well above what the prompt's word limit needs, so a wordy reply isn't cut off and thrown away. The reply is
     * JSON with a paragraph per company, so it grows with the holdings; 1000 was cut off. Only tokens used are billed,
     * so even a full 10K reply is about half a penny on Haiku.
     */
    static final int MAX_REPLY_TOKENS = 10_000;
    /** For news triage hasn't judged: below this the company is only mentioned in passing. */
    private static final float MIN_MATCH = 0.5f;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.UK);

    private static final Logger log = LoggerFactory.getLogger(WhatHappenedService.class);

    private final NamedParameterJdbcTemplate jdbc;
    private final ClaudeClient claude;
    private final AppProperties.Claude config;
    private final MeterRegistry registry;
    /** The last reply for each kind, so a preview or a retried send with the same items doesn't ask again. */
    private final Map<EmailKind, Answer> answers = new ConcurrentHashMap<>();

    private Clock clock = Clock.systemUTC();

    WhatHappenedService(NamedParameterJdbcTemplate jdbc, ClaudeClient claude, AppProperties props,
                        MeterRegistry registry) {
        this.jdbc = jdbc;
        this.claude = claude;
        this.config = props.claude();
        this.registry = registry;
        // Registered up front, so the first of each shows as an increase rather than a new series.
        for (EmailKind kind : EmailKind.values()) {
            if (kind != EmailKind.YEARLY) {
                for (Outcome outcome : Outcome.values()) {
                    paragraphs(kind, outcome);
                }
            }
        }
        requests("success");
        requests("error");
    }

    private enum Outcome {
        WRITTEN, NOTHING, FAILED
    }

    private record Answer(String prompt, Optional<String> paragraph) {
    }

    /** A filing or headline; {@code main} is set on headlines triage says are about the company. */
    private record Item(long companyId, String line, boolean filing, boolean main, Instant at) {
    }

    /** For tests: what time it is. Also forgets earlier replies. */
    void use(Clock clock) {
        this.clock = clock;
        answers.clear();
    }

    /**
     * The paragraph for the London dates {@code first} to {@code last}, up to now;
     * {@link EmailFormat#NOTHING_HAPPENED} when there's no news or Claude finds none worth telling, and
     * {@link EmailFormat#SUMMARY_FAILED} when it can't be written. Empty when there's no API key.
     */
    Optional<String> paragraph(EmailKind kind, LocalDate first, LocalDate last) {
        if (!claude.configured()) {
            return Optional.empty();
        }
        try {
            List<String> items = items(first, last);
            if (items.isEmpty()) {
                log.info("No filings or headlines for the {} email's \"What happened\" ({} to {})", kind.label(),
                        first, last);
                return counted(kind, Outcome.NOTHING, EmailFormat.NOTHING_HAPPENED);
            }
            String system = WhatHappenedPrompt.system(kind, first, last);
            String user = WhatHappenedPrompt.user(items);
            Answer known = answers.get(kind);
            if (known != null && known.prompt().equals(system + user)) {
                return known.paragraph();
            }
            ClaudeClient.Reply reply = request(system, user);
            tokens(reply.model(), "input", reply.inputTokens());
            tokens(reply.model(), "output", reply.outputTokens());
            Optional<String> paragraph = usable(kind, reply);
            answers.put(kind, new Answer(system + user, paragraph));
            return paragraph;
        } catch (RuntimeException e) {
            log.warn("The {} email has no \"What happened\" summary: {}", kind.label(), e.getClass().getSimpleName());
            return counted(kind, Outcome.FAILED, EmailFormat.SUMMARY_FAILED);
        }
    }

    private ClaudeClient.Reply request(String system, String user) {
        Timer.Sample sample = Timer.start(registry);
        String outcome = "error";
        try {
            ClaudeClient.Reply reply = claude.completeJson(system, user, MAX_REPLY_TOKENS,
                    WhatHappenedPrompt.SCHEMA);
            outcome = "success";
            store(system, user, reply);
            return reply;
        } finally {
            sample.stop(requests(outcome));
        }
    }

    /** Keeps the whole exchange, so a reply that can't be used can be read afterwards. Never fails the email. */
    private void store(String system, String user, ClaudeClient.Reply reply) {
        try {
            jdbc.update("""
                    insert into claude_exchange (purpose, model, max_tokens, system_prompt, user_prompt, response,
                                                 stop_reason, input_tokens, output_tokens)
                    values ('what-happened', :model, :maxTokens, :system, :user, :response, :stop, :in, :out)
                    """, new MapSqlParameterSource("model", reply.model())
                    .addValue("maxTokens", MAX_REPLY_TOKENS)
                    .addValue("system", system)
                    .addValue("user", user)
                    .addValue("response", reply.text())
                    .addValue("stop", reply.stop().name())
                    .addValue("in", reply.inputTokens())
                    .addValue("out", reply.outputTokens()));
        } catch (RuntimeException e) {
            log.warn("Couldn't keep the \"What happened\" prompt and reply: {}", e.getClass().getSimpleName());
        }
    }

    private Optional<String> usable(EmailKind kind, ClaudeClient.Reply reply) {
        if (reply.stop() != ClaudeClient.Stop.COMPLETE || reply.text().isBlank()) {
            log.warn("The {} email has no \"What happened\" summary: unusable reply ({})", kind.label(), reply.stop());
            return counted(kind, Outcome.FAILED, EmailFormat.SUMMARY_FAILED);
        }
        String section = section(reply.text());
        if (section.isEmpty()) {
            log.info("Claude found nothing worth telling in the {} email's \"What happened\"", kind.label());
            return counted(kind, Outcome.NOTHING, EmailFormat.NOTHING_HAPPENED);
        }
        return counted(kind, Outcome.WRITTEN, section);
    }

    /**
     * The reply as the email takes it: a line for the overview, then a "name: news" line for each company. A
     * colon in the overview would have it read as a company's line, so it becomes a comma.
     */
    private static String section(String json) {
        JsonNode reply = JsonMapper.shared().readTree(json);
        List<String> lines = new ArrayList<>();
        lines.add(oneLine(reply.path("overview").asString("")).replace(": ", ", "));
        reply.path("companies").forEach(company -> {
            String name = oneLine(company.path("name").asString("").replace(":", " "));
            String news = oneLine(company.path("news").asString(""));
            if (!name.isEmpty() && !news.isEmpty()) {
                lines.add(name + ": " + news);
            }
        });
        lines.removeIf(String::isEmpty);
        return String.join("\n", lines);
    }

    /** Filings first, then headlines about a company, then the rest, newest first within each, to the limits. */
    private List<String> items(LocalDate first, LocalDate last) {
        Instant from = first.atStartOfDay(PortfolioSnapshotService.LONDON).toInstant();
        Instant end = last.plusDays(1).atStartOfDay(PortfolioSnapshotService.LONDON).toInstant();
        Instant now = clock.instant();
        MapSqlParameterSource p = new MapSqlParameterSource("from", Timestamp.from(from))
                .addValue("to", Timestamp.from(end.isAfter(now) ? now : end))
                .addValue("minMatch", MIN_MATCH);
        List<Item> found = new ArrayList<>(filings(p));
        found.addAll(headlines(p));
        found.sort((a, b) -> a.filing() != b.filing() ? Boolean.compare(b.filing(), a.filing())
                : a.main() != b.main() ? Boolean.compare(b.main(), a.main()) : b.at().compareTo(a.at()));

        List<String> lines = new ArrayList<>();
        Map<Long, Integer> perCompany = new HashMap<>();
        int room = config.maxInputChars();
        for (Item item : found) {
            if (lines.size() == MAX_ITEMS) {
                break;
            }
            if (perCompany.getOrDefault(item.companyId(), 0) < MAX_PER_COMPANY && item.line().length() < room) {
                perCompany.merge(item.companyId(), 1, Integer::sum);
                room -= item.line().length() + 1;
                lines.add(item.line());
            }
        }
        return lines;
    }

    private List<Item> filings(MapSqlParameterSource p) {
        return jdbc.query("""
                select c.id, c.name, f.type, f.title, f.summary, f.filed_at
                from filing f
                join company c on c.id = f.company_id
                join watchlist_item w on w.company_id = c.id
                where w.status = 'OWNED' and not f.noisy and f.filed_at >= :from and f.filed_at < :to
                """, p, (rs, i) -> {
            Instant at = rs.getTimestamp("filed_at").toInstant();
            String summary = rs.getString("summary");
            String type = rs.getString("type");
            String what = summary != null ? summary
                    : (type == null || type.isBlank() ? "" : type + ": ") + rs.getString("title");
            return new Item(rs.getLong("id"), line(rs.getString("name"), "filing", at, what), true, false, at);
        });
    }

    /** One report of each story for each company. */
    private List<Item> headlines(MapSqlParameterSource p) {
        return jdbc.query("""
                select distinct on (c.id, coalesce(a.story_id, a.id))
                       c.id, c.name, a.title, a.published_at, coalesce(ac.ai_relevance = 'MAIN', false) as main
                from article a
                join article_company ac on ac.article_id = a.id
                join company c on c.id = ac.company_id
                join watchlist_item w on w.company_id = c.id
                where w.status = 'OWNED' and a.published_at >= :from and a.published_at < :to
                  and (ac.ai_relevance in ('MAIN', 'AFFECTS')
                       or (ac.ai_relevance is null and ac.relevance >= :minMatch))
                  and not exists (select 1 from blocked_publisher b where b.name_key = lower(trim(a.publisher)))
                order by c.id, coalesce(a.story_id, a.id), main desc, a.published_at, a.id
                """, p, (rs, i) -> {
            Instant at = rs.getTimestamp("published_at").toInstant();
            return new Item(rs.getLong("id"), line(rs.getString("name"), "headline", at, rs.getString("title")),
                    false, rs.getBoolean("main"), at);
        });
    }

    private static String line(String company, String kind, Instant at, String what) {
        return "- " + company + ", " + kind + " on " + DAY.format(at.atZone(PortfolioSnapshotService.LONDON)) + ": "
                + oneLine(what);
    }

    private static String oneLine(String text) {
        return text.replaceAll("\\s+", " ").strip();
    }

    /** Counts each paragraph worked out, for previews and test sends too; a remembered reply isn't counted again. */
    private Optional<String> counted(EmailKind kind, Outcome outcome, String paragraph) {
        paragraphs(kind, outcome).increment();
        return Optional.of(paragraph);
    }

    private Counter paragraphs(EmailKind kind, Outcome outcome) {
        return registry.counter("folio.email.what.happened", "kind", kind.label(),
                "outcome", outcome.name().toLowerCase(Locale.ROOT));
    }

    /** Shared with filing summaries and news triage. */
    private Timer requests(String outcome) {
        return Timer.builder("folio.claude.request")
                .description("Requests to the Claude API")
                .tag("outcome", outcome)
                .register(registry);
    }

    private void tokens(String model, String direction, long count) {
        registry.counter("folio.claude.tokens", "model", model, "direction", direction).increment(count);
    }
}
