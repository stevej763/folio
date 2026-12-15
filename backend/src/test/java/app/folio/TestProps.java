package app.folio;

import java.util.List;

import app.folio.config.AppProperties;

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
                        new AppProperties.Rss("test-agent", 100, "https://yahoo-rss.test", "https://gnews.test"),
                        new AppProperties.Fca("https://fca.test/search?index=nsm-search", "https://fca.test/artefacts/", 2, 3),
                        new AppProperties.CompaniesHouse("ch-key", "https://ch.test", "https://ch-docs.test"),
                        new AppProperties.Marketaux("mx-key", "https://mx.test/v1", 3),
                        new AppProperties.Guardian("g-key", "https://guardian.test", 2),
                        new AppProperties.Trading212("https://t212.test/api/v0",
                                List.of(new AppProperties.Trading212Account(
                                        app.folio.trading212.BrokerAccount.ISA, "isa-key", "isa-secret")),
                                java.time.Duration.ofMinutes(15), java.time.Duration.ofHours(2),
                                java.time.Duration.ofHours(1), java.time.Duration.ofHours(6))),
                new AppProperties.Ingest(false, 7, 30, java.time.Duration.ofMinutes(15), java.util.Map.of(), java.util.Map.of()),
                new AppProperties.MarketData(List.of()),
                List.of(),
                new AppProperties.Claude(true, "claude-key", "https://claude.test", "claude-haiku-5-5", 12000, 300,
                        100, 500_000, 7,
                        new AppProperties.Triage(true, 600_000, 2)));
    }
}
