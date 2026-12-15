package app.folio;

import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import app.folio.calendar.BankHolidayClient;
import app.folio.companieshouse.CompaniesHouseClient;
import app.folio.fca.FcaNsmClient;
import app.folio.finnhub.FinnhubClient;
import app.folio.guardian.GuardianClient;
import app.folio.trading212.Trading212Client;
import app.folio.marketaux.MarketauxClient;
import app.folio.gleif.GleifClient;
import app.folio.market.FxService;
import app.folio.rss.RssClient;
import app.folio.sec.SecClient;
import app.folio.summary.ClaudeClient;
import app.folio.yahoo.YahooClient;

/**
 * Base for tests that need the full app on a real Postgres (Testcontainers). Every external API is
 * mocked; keeping the same set of mocks everywhere lets Spring reuse one application context.
 */
@SpringBootTest
@AutoConfigureMockMvc
// Tests leave metrics export off by default; this keeps the Prometheus endpoint in the shared context.
@AutoConfigureMetrics
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    @MockitoBean
    protected FinnhubClient finnhub;

    @MockitoBean
    protected SecClient sec;

    @MockitoBean
    protected YahooClient yahoo;

    @MockitoBean
    protected GleifClient gleif;

    @MockitoBean
    protected FxService fx;

    @MockitoBean
    protected RssClient rss;

    @MockitoBean
    protected FcaNsmClient fcaNsm;

    @MockitoBean
    protected CompaniesHouseClient companiesHouse;

    @MockitoBean
    protected MarketauxClient marketaux;

    @MockitoBean
    protected GuardianClient guardian;

    @MockitoBean
    protected Trading212Client trading212;

    @MockitoBean
    protected JavaMailSender mailSender;

    @MockitoBean
    protected BankHolidayClient bankHolidays;

    @MockitoBean
    protected ClaudeClient claude;
}
