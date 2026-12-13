package app.newstracker.market;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Optional;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import app.newstracker.market.Symbols.ParsedSymbol;
import app.newstracker.yahoo.YahooClient;
import app.newstracker.yahoo.YahooClient.ChartMeta;

@Component
@Order(1)
public class YahooQuoteProvider implements QuoteProvider {

    private final YahooClient yahoo;

    public YahooQuoteProvider(YahooClient yahoo) {
        this.yahoo = yahoo;
    }

    @Override
    public String name() {
        return "yahoo";
    }

    @Override
    public boolean supports(ParsedSymbol symbol) {
        return true;
    }

    @Override
    public Optional<Quote> quote(ParsedSymbol symbol) {
        return quoteRaw(symbol.symbol());
    }

    /** Quotes any Yahoo symbol, including indices (^FTSE) and FX (GBPUSD=X). */
    public Optional<Quote> quoteRaw(String yahooSymbol) {
        return yahoo.chart(yahooSymbol)
                .filter(m -> m.regularMarketPrice() != null)
                .map(m -> toQuote(yahooSymbol, m));
    }

    static Quote toQuote(String symbol, ChartMeta meta) {
        BigDecimal price = meta.regularMarketPrice();
        BigDecimal previous = meta.chartPreviousClose();
        BigDecimal change = previous == null ? null : price.subtract(previous);
        BigDecimal changePercent = meta.regularMarketChangePercent();
        if (changePercent == null && previous != null && previous.signum() != 0) {
            changePercent = change.multiply(BigDecimal.valueOf(100)).divide(previous, MathContext.DECIMAL64);
        }
        return new Quote(symbol, price, Currencies.normalize(meta.currency()), previous, change, changePercent,
                meta.marketTime(), "yahoo");
    }
}
