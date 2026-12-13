package app.newstracker.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.market.Symbols.ParsedSymbol;

/** Fallback for US listings; Finnhub's free tier does not quote London. */
@Component
@Order(2)
public class FinnhubQuoteProvider implements QuoteProvider {

    private final FinnhubClient finnhub;

    public FinnhubQuoteProvider(FinnhubClient finnhub) {
        this.finnhub = finnhub;
    }

    @Override
    public String name() {
        return "finnhub";
    }

    @Override
    public boolean supports(ParsedSymbol symbol) {
        return symbol.market() == Market.US && finnhub.isConfigured();
    }

    @Override
    public Optional<Quote> quote(ParsedSymbol symbol) {
        return finnhub.quote(Symbols.forFinnhub(symbol)).map(q -> new Quote(
                symbol.symbol(),
                BigDecimal.valueOf(q.current()),
                "USD",
                BigDecimal.valueOf(q.previousClose()),
                q.change() == null ? null : BigDecimal.valueOf(q.change()),
                q.percentChange() == null ? null : BigDecimal.valueOf(q.percentChange()),
                Instant.ofEpochSecond(q.timestamp()),
                "finnhub"));
    }
}
