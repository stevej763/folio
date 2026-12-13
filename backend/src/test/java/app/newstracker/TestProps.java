package app.newstracker;

import java.util.List;

import app.newstracker.config.AppProperties;

/** AppProperties pointing every provider at fake hosts, for unit tests. */
public final class TestProps {

    private TestProps() {
    }

    public static AppProperties create() {
        return new AppProperties(
                new AppProperties.Providers(
                        new AppProperties.Finnhub("secret", "https://finnhub.test/api/v1", 6000),
                        new AppProperties.Sec("ua", "https://data.sec.test", "https://www.sec.test", 100),
                        new AppProperties.Yahoo("https://yahoo.test", "test-agent", 100),
                        new AppProperties.Gleif("https://gleif.test/api/v1"),
                        new AppProperties.Frankfurter("https://fx.test/v1"),
                        new AppProperties.Rss("test-agent", 100, "https://yahoo-rss.test", "https://gnews.test")),
                new AppProperties.Ingest(false, 7, java.time.Duration.ofMinutes(15), java.util.Map.of()),
                new AppProperties.MarketData(List.of()),
                List.of());
    }
}
