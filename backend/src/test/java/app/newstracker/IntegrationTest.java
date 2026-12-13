package app.newstracker;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import app.newstracker.companieshouse.CompaniesHouseClient;
import app.newstracker.fca.FcaNsmClient;
import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.guardian.GuardianClient;
import app.newstracker.trading212.Trading212Client;
import app.newstracker.marketaux.MarketauxClient;
import app.newstracker.gleif.GleifClient;
import app.newstracker.market.FxService;
import app.newstracker.rss.RssClient;
import app.newstracker.sec.SecClient;
import app.newstracker.yahoo.YahooClient;

/**
 * Base for tests that need the full app on a real Postgres (Testcontainers). Every external API is
 * mocked; keeping the same set of mocks everywhere lets Spring reuse one application context.
 */
@SpringBootTest
@AutoConfigureMockMvc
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
}
