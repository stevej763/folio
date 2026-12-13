package app.newstracker.ingest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import app.newstracker.company.Company;
import app.newstracker.market.Market;
import app.newstracker.market.Symbols;
import app.newstracker.news.ArticleCompany.MatchType;

/**
 * Decides which tracked companies an article is about, and how strongly.
 * <ul>
 *   <li>Provider tagged the company: 0.5, plus 0.4 if it is named in the title or 0.2 if in the summary.</li>
 *   <li>Not tagged, but named in the title: 0.6; named only in the summary: 0.3.</li>
 *   <li>Articles tagged with many symbols are usually market round-ups, so their scores are cut to 30%.</li>
 * </ul>
 * "Named" means a company name/alias, or its symbol written as a symbol. London symbols only count in
 * explicit forms (LON:VOD, (VOD.L), VOD.L) because short codes like BP or NXT are easily confused with
 * ordinary words; US tickers of 3+ letters count on their own, as US headlines use them that way.
 */
@Component
public class RelevanceScorer {

    static final int ROUNDUP_TAG_COUNT = 10;
    static final float ROUNDUP_FACTOR = 0.3f;

    private final Map<String, Pattern> symbolPatterns = new ConcurrentHashMap<>();
    private final Map<String, Pattern> namePatterns = new ConcurrentHashMap<>();

    public record Match(MatchType type, float relevance, Float sentiment) {
    }

    public Map<Company, Match> score(RawArticle article, List<Company> companies) {
        Map<String, Float> tags = new LinkedHashMap<>();
        article.tickerTags().forEach(t -> tags.put(
                Symbols.tryParse(t.ticker()).map(Symbols.ParsedSymbol::symbol).orElse(t.ticker()), t.sentiment()));
        boolean roundup = tags.size() > ROUNDUP_TAG_COUNT;
        String title = article.title() == null ? "" : article.title();
        String summary = article.summary() == null ? "" : article.summary();

        Map<Company, Match> matches = new LinkedHashMap<>();
        for (Company company : companies) {
            boolean tagged = tags.containsKey(company.getSymbol());
            boolean inTitle = mentions(title, company);
            boolean inSummary = !inTitle && mentions(summary, company);

            float relevance;
            if (tagged) {
                relevance = 0.5f + (inTitle ? 0.4f : inSummary ? 0.2f : 0f);
            } else if (inTitle) {
                relevance = 0.6f;
            } else if (inSummary) {
                relevance = 0.3f;
            } else {
                continue;
            }
            if (roundup) {
                relevance *= ROUNDUP_FACTOR;
            }
            matches.put(company, new Match(tagged ? MatchType.PROVIDER_TAG : MatchType.KEYWORD,
                    Math.min(1f, relevance), tags.get(company.getSymbol())));
        }
        return matches;
    }

    boolean mentions(String text, Company company) {
        if (text.isEmpty()) {
            return false;
        }
        Pattern symbol = symbolPatterns.computeIfAbsent(company.getSymbol(), s -> symbolPattern(company));
        if (symbol.matcher(text).find()) {
            return true;
        }
        return names(company).stream().anyMatch(name -> mentionsName(text, name));
    }

    private static Set<String> names(Company company) {
        List<String> all = new ArrayList<>(company.getAliases());
        all.add(company.getName());
        return all.stream().filter(n -> n != null && n.length() >= 3).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Names match case-insensitively ("Nvidia" for "NVIDIA") but must start with a capital letter in the
     * text, so that "apple pie" or "next week" do not count.
     */
    private boolean mentionsName(String text, String name) {
        Matcher m = namePatterns.computeIfAbsent(name, n -> Pattern.compile(
                "(?<![\\p{L}\\p{N}])" + Pattern.quote(n) + "(?![\\p{L}\\p{N}])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)).matcher(text);
        while (m.find()) {
            if (Character.isUpperCase(text.charAt(m.start()))) {
                return true;
            }
        }
        return false;
    }

    private static Pattern symbolPattern(Company company) {
        String base = company.getBaseSymbol();
        // Share classes appear with a dash or a dot: BT-A / BT.A, BRK-B / BRK.B.
        String t = "(?:" + Pattern.quote(base) + (base.contains("-") ? "|" + Pattern.quote(base.replace('-', '.')) : "") + ")";
        String end = "(?![A-Za-z0-9])";
        String pattern;
        if (company.getMarket() == Market.UK) {
            pattern = "(?:LON|LSE|AIM)\\s*:\\s*" + t + end
                    + "|\\(" + t + "(?:\\.L)?\\)"
                    + "|(?<![A-Za-z0-9])" + t + "\\.L" + end;
        } else {
            String explicit = "\\$" + t + end + "|\\(" + t + "\\)|(?:NASDAQ|NYSE|AMEX|Nasdaq|NYSEARCA)\\s*:\\s*" + t + end;
            pattern = base.length() >= 3 ? "(?<![A-Za-z0-9$])" + t + end + "|" + explicit : explicit;
        }
        return Pattern.compile(pattern);
    }
}
