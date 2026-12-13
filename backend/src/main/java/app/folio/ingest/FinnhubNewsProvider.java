package app.folio.ingest;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;

import app.folio.company.Company;
import app.folio.finnhub.FinnhubClient;
import app.folio.finnhub.FinnhubModels.NewsItem;
import app.folio.ingest.RawArticle.TickerTag;
import app.folio.market.Market;
import app.folio.market.Symbols;
import tools.jackson.databind.json.JsonMapper;

/** Finnhub company news. The free tier only covers US companies. */
@Component
public class FinnhubNewsProvider implements CompanyNewsProvider {

    private final FinnhubClient finnhub;
    private final JsonMapper json;

    public FinnhubNewsProvider(FinnhubClient finnhub, JsonMapper json) {
        this.finnhub = finnhub;
        this.json = json;
    }

    @Override
    public String name() {
        return "finnhub";
    }

    @Override
    public boolean isEnabled() {
        return finnhub.isConfigured();
    }

    @Override
    public boolean supports(Company company) {
        return company.getMarket() == Market.US;
    }

    @Override
    public List<RawArticle> fetch(Company company, Instant since) {
        LocalDate from = LocalDate.ofInstant(since, ZoneOffset.UTC);
        LocalDate to = LocalDate.now(ZoneOffset.UTC);
        return finnhub.companyNews(Symbols.forFinnhub(company.parsedSymbol()), from, to).stream()
                .filter(item -> !item.publishedAt().isBefore(since))
                .map(this::toRaw)
                .toList();
    }

    private RawArticle toRaw(NewsItem item) {
        List<TickerTag> tags = item.related() == null ? List.of() : Arrays.stream(item.related().split(","))
                .map(String::trim)
                .filter(t -> !t.isEmpty())
                .map(t -> new TickerTag(Symbols.tryParse(t).map(Symbols.ParsedSymbol::symbol).orElse(t), null))
                .toList();
        return new RawArticle(name(), Long.toString(item.id()), item.url(), item.headline(), item.summary(),
                item.source(), item.image(), item.publishedAt(), tags, json.writeValueAsString(item));
    }
}
