package app.folio.triage;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.ApplicationEventPublisher;

import app.folio.company.Company;
import app.folio.ai.AiSettings;
import app.folio.config.AppProperties;
import app.folio.ingest.RawArticle;
import app.folio.ingest.RelevanceScorer;
import app.folio.market.Symbols;
import app.folio.summary.ClaudeClient;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Runs labelled sample headlines through the keyword matcher and then the real model, and writes what each
 * got right to {@code build/triage-eval.md}. It costs money (about a cent), so it only runs when asked:
 *
 * <pre>FOLIO_TRIAGE_EVAL=true ANTHROPIC_API_KEY=... ./gradlew test --rerun --tests '*TriageEval'</pre>
 */
@EnabledIfEnvironmentVariable(named = "FOLIO_TRIAGE_EVAL", matches = "true")
class TriageEval {

    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");
    /** The columns after symbol and name. The second is another report of the first. */
    private static final List<String> EXPECTED = List.of("MAIN", "MAIN", "AFFECTS", "MENTION", "UNRELATED");

    private record Item(long id, String symbol, int column, String title) {
    }

    private record Verdict(AiRelevance relevance, long story) {
    }

    @Test
    void sampleHeadlines() throws Exception {
        List<Company> companies = new ArrayList<>();
        List<Item> items = new ArrayList<>();
        for (String line : sample()) {
            String[] f = line.split("\\|");
            companies.add(company(f[0], f[1]));
            // The repeat report arrives last.
            for (int column : new int[] {0, 2, 3, 4, 1}) {
                items.add(new Item(items.size() + 1, f[0], column, f[2 + column]));
            }
        }

        // What the keyword matcher does with each headline, as ingest would.
        RelevanceScorer scorer = new RelevanceScorer();
        Map<String, List<Item>> queue = new LinkedHashMap<>();
        companies.forEach(c -> queue.put(c.getSymbol(), new ArrayList<>()));
        List<String> missed = new ArrayList<>();
        List<String> extra = new ArrayList<>();
        for (Item item : items) {
            var matches = scorer.score(new RawArticle("eval", null, "https://x/" + item.id(), item.title(), null,
                    null, null, NOW, List.of(), null), companies);
            boolean own = false;
            for (var match : matches.entrySet()) {
                String symbol = match.getKey().getSymbol();
                if (match.getValue().relevance() < TriageStore.MIN_MATCH) {
                    continue;
                }
                if (symbol.equals(item.symbol())) {
                    own = true;
                } else {
                    queue.get(symbol).add(item);
                    extra.add(symbol + " also matched: " + item.title());
                }
            }
            if (!own && item.column() < 4) {
                missed.add(item.symbol() + " " + EXPECTED.get(item.column()) + ": " + item.title());
            }
            // Judged even when the matcher missed it, to measure the model on its own.
            queue.get(item.symbol()).add(item);
        }

        Map<String, Verdict> verdicts = new LinkedHashMap<>();
        TriageStore.Usage usage = run(companies, queue, verdicts);
        report(companies, items, queue, verdicts, missed, extra, usage);
    }

    /** The real sweeper, prompt and client, over a store held in memory. */
    private static TriageStore.Usage run(List<Company> companies, Map<String, List<Item>> queue,
                                         Map<String, Verdict> verdicts) {
        TriageStore store = mock(TriageStore.class);
        Map<Long, Long> storyOfArticle = new LinkedHashMap<>();
        long[] used = new long[4];
        List<TriageStore.Company> rows = new ArrayList<>();
        for (int i = 0; i < companies.size(); i++) {
            rows.add(new TriageStore.Company(i, companies.get(i).getSymbol(), companies.get(i).getName(), null));
        }
        when(store.companiesWithPending(any())).thenReturn(rows);
        when(store.stories(anyLong(), any())).thenReturn(List.of());
        when(store.pending(anyLong(), any())).thenAnswer(call -> {
            List<Item> items = queue.get(rows.get(Math.toIntExact(call.getArgument(0))).symbol());
            List<TriageStore.Pending> pending = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                Item item = items.get(i);
                pending.add(new TriageStore.Pending(item.id(), item.title(), null, null,
                        NOW.minus(Duration.ofMinutes(100 - i)), storyOfArticle.get(item.id())));
            }
            return pending;
        });
        when(store.usageSince(any()))
                .thenAnswer(call -> new TriageStore.Usage((int) used[0], (int) used[1], used[2], used[3]));
        doAnswer(call -> {
            String symbol = rows.get(Math.toIntExact(call.getArgument(0))).symbol();
            verdicts.put(symbol + "/" + call.getArgument(1), new Verdict(call.getArgument(2), call.getArgument(3)));
            storyOfArticle.putIfAbsent(call.getArgument(1), call.getArgument(3));
            return null;
        }).when(store).judged(anyLong(), anyLong(), any(), anyLong(), any());
        doAnswer(call -> {
            used[0]++;
            used[1] += (int) call.getArgument(1);
            used[2] += (long) call.getArgument(2);
            used[3] += (long) call.getArgument(3);
            if (call.getArgument(5) != null) {
                System.out.println("Call failed: " + call.getArgument(5));
            }
            return null;
        }).when(store).called(any(), anyInt(), anyLong(), anyLong(), anyString(), any());

        AppProperties props = new AppProperties(null, null, null, List.of(), new AppProperties.Claude(
                System.getenv("ANTHROPIC_API_KEY"), "https://api.anthropic.com", "claude-haiku-5-5", 12000, 300, 100,
                500_000, 7, new AppProperties.Triage(600_000, 2)));
        AiSettings settings = mock(AiSettings.class);
        when(settings.get()).thenReturn(new AiSettings.Switches(false, true));
        TriageSweeper sweeper = new TriageSweeper(store, new ClaudeClient(props), props,
                new TriageMetrics(new SimpleMeterRegistry()), mock(ApplicationEventPublisher.class), settings);
        sweeper.use(Clock.fixed(NOW, ZoneOffset.UTC));
        sweeper.sweep();
        return new TriageStore.Usage((int) used[0], (int) used[1], used[2], used[3]);
    }

    private static void report(List<Company> companies, List<Item> items, Map<String, List<Item>> queue,
                               Map<String, Verdict> verdicts, List<String> missed, List<String> extra,
                               TriageStore.Usage usage) throws IOException {
        int judged = 0;
        int exact = 0;
        int dimRight = 0;
        int repeats = 0;
        int grouped = 0;
        List<String> wrong = new ArrayList<>();
        List<String> groups = new ArrayList<>();
        Map<String, Integer> byLevel = new LinkedHashMap<>();
        for (Item item : items) {
            Verdict v = verdicts.get(item.symbol() + "/" + item.id());
            if (v == null) {
                wrong.add(item.symbol() + " got no verdict: " + item.title());
                continue;
            }
            judged++;
            String expected = EXPECTED.get(item.column());
            byLevel.merge(expected + " -> " + v.relevance(), 1, Integer::sum);
            if (v.relevance().name().equals(expected)) {
                exact++;
            } else {
                wrong.add(item.symbol() + " expected " + expected + ", got " + v.relevance() + ": " + item.title());
            }
            if (dimmed(v.relevance().name()) == dimmed(expected)) {
                dimRight++;
            }
        }
        for (Company company : companies) {
            Map<Long, List<Item>> stories = new LinkedHashMap<>();
            for (Item item : queue.get(company.getSymbol())) {
                Verdict v = verdicts.get(company.getSymbol() + "/" + item.id());
                if (v != null) {
                    stories.computeIfAbsent(v.story(), k -> new ArrayList<>()).add(item);
                }
            }
            for (List<Item> story : stories.values()) {
                List<Integer> columns = story.stream().filter(i -> i.symbol().equals(company.getSymbol()))
                        .map(Item::column).toList();
                // Other companies' headlines that the matcher pulled in aren't scored.
                if (columns.size() == 2 && columns.contains(0) && columns.contains(1)) {
                    grouped++;
                } else if (columns.size() > 1) {
                    groups.add(company.getSymbol() + " grouped wrongly: "
                            + String.join(" // ", story.stream().map(Item::title).toList()));
                }
            }
            repeats++;
        }

        StringBuilder out = new StringBuilder("# Triage eval\n\n");
        out.append("Judged ").append(judged).append(" of ").append(items.size()).append('\n');
        out.append("Exact level: ").append(exact).append('/').append(judged).append('\n');
        out.append("Dimmed or not, as expected: ").append(dimRight).append('/').append(judged).append('\n');
        out.append("Repeat reports grouped: ").append(grouped).append('/').append(repeats).append('\n');
        out.append("Calls: ").append(usage.calls()).append(", tokens in ").append(usage.inputTokens())
                .append(", out ").append(usage.outputTokens()).append(", about $")
                .append((usage.inputTokens() * 0.10 + usage.outputTokens() * 0.50) / 1_000_000).append('\n');
        section(out, "Expected -> got", byLevel.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue())
                .sorted().toList());
        section(out, "Disagreements", wrong);
        section(out, "Wrong groups", groups);
        section(out, "Keyword matcher missed (never reaches the model in the app)", missed);
        List<String> crossed = new ArrayList<>();
        for (String line : extra) {
            String symbol = line.substring(0, line.indexOf(' '));
            String title = line.substring(line.indexOf(": ") + 2);
            items.stream().filter(i -> i.title().equals(title)).forEach(i -> {
                Verdict v = verdicts.get(symbol + "/" + i.id());
                crossed.add(line + " -> " + (v == null ? "no verdict" : v.relevance()));
            });
        }
        section(out, "Keyword matcher's other matches, and what the model said", crossed.stream().distinct().toList());
        Files.createDirectories(Path.of("build"));
        Files.writeString(Path.of("build/triage-eval.md"), out);
    }

    private static boolean dimmed(String level) {
        return level.equals("MENTION") || level.equals("UNRELATED");
    }

    private static void section(StringBuilder out, String title, List<String> lines) {
        out.append("\n## ").append(title).append(" (").append(lines.size()).append(")\n\n");
        lines.forEach(line -> out.append("- ").append(line).append('\n'));
    }

    private static List<String> sample() throws IOException {
        try (var in = TriageEval.class.getResourceAsStream("/triage-eval.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        }
    }

    /** With the aliases the app would give it when added (CompanyNames isn't public). */
    @SuppressWarnings("unchecked")
    private static Company company(String symbol, String name) throws Exception {
        var aliases = Class.forName("app.folio.company.CompanyNames").getDeclaredMethod("aliasesFor", String.class);
        aliases.setAccessible(true);
        Company company = new Company(Symbols.parse(symbol), name, "GBX");
        company.setAliases((List<String>) aliases.invoke(null, name));
        return company;
    }
}
