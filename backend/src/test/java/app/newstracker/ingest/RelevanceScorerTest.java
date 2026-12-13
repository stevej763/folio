package app.newstracker.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import app.newstracker.company.Company;
import app.newstracker.ingest.RawArticle.TickerTag;
import app.newstracker.market.Symbols;
import app.newstracker.news.ArticleCompany.MatchType;

class RelevanceScorerTest {

    private final RelevanceScorer scorer = new RelevanceScorer();
    private final Company vodafone = company("VOD.L", "Vodafone Group Public Limited Company", "Vodafone Group", "Vodafone");
    private final Company bt = company("BT-A.L", "BT Group plc", "BT Group", "BT");
    private final Company next = company("NXT.L", "Next plc");
    private final Company apple = company("AAPL", "Apple Inc.", "Apple");
    private final List<Company> all = List.of(vodafone, bt, next, apple);

    @Test
    void ukSymbolsOnlyCountInExplicitForms() {
        assertThat(scorer.mentions("Shares in Vodafone (LON:VOD) rose", vodafone)).isTrue();
        assertThat(scorer.mentions("BT Group (BT.A.L) results", bt)).isTrue();
        assertThat(scorer.mentions("BT-A.L slips", bt)).isTrue();
        assertThat(scorer.mentions("VOD.L hits a 52-week high", vodafone)).isTrue();
        assertThat(scorer.mentions("Next week markets look calm", next)).isFalse();
        assertThat(scorer.mentions("NXT and other codes", next)).isFalse();
        assertThat(scorer.mentions("Retailer Next plc lifts guidance", next)).isTrue();
    }

    @Test
    void namesMustBeCapitalised() {
        assertThat(scorer.mentions("Nvidia and Apple lead gains", apple)).isTrue();
        assertThat(scorer.mentions("an apple a day", apple)).isFalse();
        assertThat(scorer.mentions("AAPL slips after event", apple)).isTrue();
    }

    @Test
    void taggedAndNamedScoresHighest() {
        var article = raw("Vodafone beats forecasts", null, List.of(new TickerTag("vod.l", null)));
        var match = scorer.score(article, all).get(vodafone);
        assertThat(match.type()).isEqualTo(MatchType.PROVIDER_TAG);
        assertThat(match.relevance()).isEqualTo(0.9f);
        assertThat(scorer.score(article, all)).containsOnlyKeys(vodafone);
    }

    @Test
    void keywordOnlyAndSummaryOnly() {
        assertThat(scorer.score(raw("Vodafone to cut jobs", null, List.of()), all).get(vodafone).relevance()).isEqualTo(0.6f);
        assertThat(scorer.score(raw("Telecoms shake-up", "Vodafone and BT Group both named", List.of()), all))
                .containsOnlyKeys(vodafone, bt)
                .allSatisfy((c, m) -> assertThat(m.relevance()).isEqualTo(0.3f));
        assertThat(scorer.score(raw("Gilts rally as inflation cools", null, List.of()), all)).isEmpty();
    }

    @Test
    void roundUpsAreDownWeighted() {
        List<TickerTag> many = IntStream.range(0, 12).mapToObj(i -> new TickerTag("T" + i, null))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        many.add(new TickerTag("VOD.L", null));
        var match = scorer.score(raw("Stocks to watch this week", null, many), all).get(vodafone);
        assertThat(match.relevance()).isEqualTo(0.5f * RelevanceScorer.ROUNDUP_FACTOR);
    }

    private static Company company(String symbol, String name, String... aliases) {
        Company c = new Company(Symbols.parse(symbol), name, "GBX");
        c.setAliases(List.of(aliases));
        return c;
    }

    private static RawArticle raw(String title, String summary, List<TickerTag> tags) {
        return new RawArticle("test", null, "https://x/" + title.hashCode(), title, summary, null, null,
                Instant.now(), tags, null);
    }
}
