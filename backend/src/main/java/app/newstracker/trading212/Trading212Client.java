package app.newstracker.trading212;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import app.newstracker.common.RateLimiter;
import app.newstracker.config.AppProperties;
import app.newstracker.config.AppProperties.Trading212Account;
import app.newstracker.trading212.Trading212Models.AccountSummary;
import app.newstracker.trading212.Trading212Models.Position;

/**
 * Read-only client for the Trading 212 public API. Each account has its own key and secret, sent as
 * HTTP Basic auth. T212 rate-limits per account and per endpoint, so each account gets its own limiters,
 * set to the documented limits.
 */
@Component
public class Trading212Client {

    private final Map<BrokerAccount, Api> apis = new EnumMap<>(BrokerAccount.class);

    public Trading212Client(RestClient.Builder builder, AppProperties props) {
        var cfg = props.providers().trading212();
        for (Trading212Account account : cfg.configuredAccounts()) {
            RestClient http = builder.clone()
                    .baseUrl(cfg.baseUrl())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, basic(account))
                    .build();
            apis.put(account.id(), new Api(http,
                    new RateLimiter(1, Duration.ofSeconds(1)),
                    new RateLimiter(1, Duration.ofSeconds(5))));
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

    private record Api(RestClient http, RateLimiter positions, RateLimiter summary) {
    }
}
