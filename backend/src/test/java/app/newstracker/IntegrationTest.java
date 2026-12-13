package app.newstracker;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import app.newstracker.finnhub.FinnhubClient;
import app.newstracker.sec.SecClient;

/**
 * Base for tests that need the full app on a real Postgres (Testcontainers). External APIs are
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
}
