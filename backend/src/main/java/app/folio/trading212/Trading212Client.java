package app.folio.trading212;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import app.folio.common.RateLimiter;
import app.folio.config.AppProperties;
import app.folio.config.AppProperties.Trading212Account;
import app.folio.trading212.Trading212Models.AccountSummary;
import app.folio.trading212.Trading212Models.Dividend;
import app.folio.trading212.Trading212Models.HistoricalOrder;
import app.folio.trading212.Trading212Models.Page;
import app.folio.trading212.Trading212Models.Position;
import app.folio.trading212.Trading212Models.Transaction;

/**
 * Read-only client for the Trading 212 public API. Each account has its own key and secret, sent as
 * HTTP Basic auth. T212 rate-limits per account and per endpoint, so each account gets its own limiters,
 * set to the documented limits.
 */
@Component
public class Trading212Client {

    /** The most T212 allows per history page. */
    static final int PAGE_SIZE = 50;

    private final Map<BrokerAccount, Api> apis = new EnumMap<>(BrokerAccount.class);
    private final String baseUrl;

    @Autowired
    public Trading212Client(RestClient.Builder builder, AppProperties props) {
        this(builder, props, RateLimiter::new);
    }

    /** Tests pass limiters that never wait, so paging through history doesn't sleep. */
    Trading212Client(RestClient.Builder builder, AppProperties props,
            BiFunction<Integer, Duration, RateLimiter> limiter) {
        var cfg = props.providers().trading212();
        this.baseUrl = cfg.baseUrl().replaceAll("/+$", "");
        for (Trading212Account account : cfg.configuredAccounts()) {
            RestClient http = builder.clone()
                    .baseUrl(cfg.baseUrl())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, basic(account))
                    .build();
            apis.put(account.id(), new Api(http,
                    limiter.apply(1, Duration.ofSeconds(1)),
                    limiter.apply(1, Duration.ofSeconds(5)),
                    limiter.apply(20, Duration.ofMinutes(1)),
                    limiter.apply(20, Duration.ofMinutes(1)),
                    limiter.apply(6, Duration.ofMinutes(1))));
        }
    }

    /** Accounts with a key and secret set, in a stable order. */
    public List<BrokerAccount> accounts() {
        return List.copyOf(apis.keySet());
    }

    public boolean isConfigured() {
        return !apis.isEmpty();
    }

    /** Every open position in the account. */
    public List<Position> positions(BrokerAccount account) {
        Api api = api(account);
        api.positions().acquire();
        Position[] positions = api.http().get().uri("/equity/positions").retrieve().body(Position[].class);
        return positions == null ? List.of() : List.of(positions);
    }

    public AccountSummary accountSummary(BrokerAccount account) {
        Api api = api(account);
        api.summary().acquire();
        return api.http().get().uri("/equity/account/summary").retrieve().body(AccountSummary.class);
    }

    /**
     * One page of filled and cancelled orders, newest first. Pass null for the first page, then the previous
     * page's {@code nextPagePath}.
     */
    public Page<HistoricalOrder> orders(BrokerAccount account, String nextPagePath) {
        Api api = api(account);
        api.orders().acquire();
        return page(api, "/equity/history/orders?limit=" + PAGE_SIZE, nextPagePath,
                new ParameterizedTypeReference<Page<HistoricalOrder>>() { });
    }

    /** One page of dividends paid, newest first; paging as for {@link #orders}. */
    public Page<Dividend> dividends(BrokerAccount account, String nextPagePath) {
        Api api = api(account);
        api.dividends().acquire();
        return page(api, "/equity/history/dividends?limit=" + PAGE_SIZE, nextPagePath,
                new ParameterizedTypeReference<Page<Dividend>>() { });
    }

    /** One page of deposits, withdrawals and other cash movements, newest first; paging as for {@link #orders}. */
    public Page<Transaction> transactions(BrokerAccount account, String nextPagePath) {
        Api api = api(account);
        api.transactions().acquire();
        return page(api, "/history/transactions?limit=" + PAGE_SIZE, nextPagePath,
                new ParameterizedTypeReference<Page<Transaction>>() { });
    }

    private <T> Page<T> page(Api api, String first, String nextPagePath, ParameterizedTypeReference<Page<T>> type) {
        String path = nextPagePath == null ? first : relative(nextPagePath);
        Page<T> page = api.http().get().uri(URI.create(baseUrl + path)).retrieve().body(type);
        return page == null ? new Page<>(List.of(), null) : page;
    }

    /**
     * T212 returns next-page paths from the host root ("/api/v0/equity/...", "/api/v0/history/..."); the
     * client's base URL already has /api/v0.
     */
    static String relative(String nextPagePath) {
        String prefix = "/api/v0/";
        int at = nextPagePath.indexOf(prefix);
        return at >= 0 ? nextPagePath.substring(at + prefix.length() - 1) : nextPagePath;
    }

    private Api api(BrokerAccount account) {
        Api api = apis.get(account);
        if (api == null) {
            throw new IllegalStateException("Trading 212 " + account + " account has no API key configured");
        }
        return api;
    }

    private static String basic(Trading212Account account) {
        String pair = account.apiKey().strip() + ":" + account.apiSecret().strip();
        return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }

    private record Api(RestClient http, RateLimiter positions, RateLimiter summary, RateLimiter orders,
                       RateLimiter dividends, RateLimiter transactions) {
    }
}
