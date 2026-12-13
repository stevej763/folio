package app.newstracker.market;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A price as the market quotes it: London shares in pence (currency GBX), US shares in USD.
 * Use {@link Currencies#toMajor} before adding values across holdings.
 */
public record Quote(String symbol,
                    BigDecimal price,
                    String currency,
                    BigDecimal previousClose,
                    BigDecimal change,
                    BigDecimal changePercent,
                    Instant asOf,
                    String source) {
}
