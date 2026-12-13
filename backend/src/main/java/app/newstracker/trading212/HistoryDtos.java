package app.newstracker.trading212;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** What the API returns for Trading 212 orders and dividends. */
public final class HistoryDtos {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    private HistoryDtos() {
    }

    /**
     * A filled order. {@code price} is per share in {@code priceCurrency} (GBX is pence); {@code netValue},
     * {@code realisedProfitLoss} and {@code fees} are in {@code walletCurrency}, the account's currency.
     */
    public record OrderDto(BrokerAccount account, String symbol, String name, String ticker, BrokerOrder.Side side,
                           String orderType, BigDecimal quantity, BigDecimal price, String priceCurrency,
                           Instant filledAt, BigDecimal netValue, String walletCurrency, BigDecimal realisedProfitLoss,
                           BigDecimal fees) {

        static OrderDto from(BrokerOrder o) {
            return new OrderDto(o.getAccount(), o.getSymbol(), o.getName(), o.getBrokerTicker(), o.getSide(),
                    o.getOrderType(), o.getQuantity(), o.getPrice(), o.getPriceCurrency(), o.getFilledAt(),
                    o.getNetValue(), o.getWalletCurrency(), o.getRealisedPl(), o.getFees());
        }
    }

    /** A dividend paid. {@code amount} is what arrived, in {@code currency}; the gross rate is per share. */
    public record DividendDto(BrokerAccount account, String symbol, String name, String ticker, BigDecimal amount,
                              String currency, BigDecimal grossPerShare, String tickerCurrency, BigDecimal quantity,
                              Instant paidOn) {

        static DividendDto from(BrokerDividend d) {
            return new DividendDto(d.getAccount(), d.getSymbol(), d.getName(), d.getBrokerTicker(), d.getAmount(),
                    d.getCurrency(), d.getGrossPerShare(), d.getTickerCurrency(), d.getQuantity(), d.getPaidOn());
        }
    }

    public record YearTotal(int year, BigDecimal amount, int payments) {
    }

    /** {@code symbol} is null for a holding outside London and the US; {@code ticker} is T212's. */
    public record CompanyTotal(String symbol, String name, String ticker, BigDecimal amount, int payments,
                               Instant lastPaidOn) {
    }

    /** Dividend totals in one currency: overall, the last 12 months, by calendar year and by company. */
    public record DividendSummary(String currency, BigDecimal total, BigDecimal last12Months, List<YearTotal> byYear,
                                  List<CompanyTotal> byCompany) {
    }

    /** One summary per currency (normally just the account currency), largest total first. */
    public static List<DividendSummary> summarise(List<BrokerDividend> all, Instant now) {
        Instant yearAgo = now.minus(java.time.Duration.ofDays(365));
        Map<String, List<BrokerDividend>> byCurrency = all.stream()
                .collect(Collectors.groupingBy(BrokerDividend::getCurrency, LinkedHashMap::new, Collectors.toList()));
        List<DividendSummary> summaries = new ArrayList<>();
        byCurrency.forEach((currency, list) -> {
            BigDecimal total = sum(list);
            BigDecimal recent = sum(list.stream().filter(d -> d.getPaidOn().isAfter(yearAgo)).toList());

            Map<Integer, List<BrokerDividend>> years = new TreeMap<>(Comparator.reverseOrder());
            list.forEach(d -> years.computeIfAbsent(d.getPaidOn().atZone(LONDON).getYear(), y -> new ArrayList<>()).add(d));
            List<YearTotal> byYear = years.entrySet().stream()
                    .map(e -> new YearTotal(e.getKey(), sum(e.getValue()), e.getValue().size())).toList();

            Map<String, List<BrokerDividend>> tickers = list.stream()
                    .collect(Collectors.groupingBy(d -> d.getSymbol() != null ? d.getSymbol() : d.getBrokerTicker()));
            List<CompanyTotal> byCompany = tickers.values().stream()
                    .map(ds -> {
                        BrokerDividend latest = ds.stream().max(Comparator.comparing(BrokerDividend::getPaidOn)).orElseThrow();
                        return new CompanyTotal(latest.getSymbol(), latest.getName(), latest.getBrokerTicker(), sum(ds),
                                ds.size(), latest.getPaidOn());
                    })
                    .sorted(Comparator.comparing(CompanyTotal::amount).reversed())
                    .toList();
            summaries.add(new DividendSummary(currency, total, recent, byYear, byCompany));
        });
        summaries.sort(Comparator.comparing(DividendSummary::total).reversed());
        return summaries;
    }

    private static BigDecimal sum(List<BrokerDividend> list) {
        return list.stream().map(BrokerDividend::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
