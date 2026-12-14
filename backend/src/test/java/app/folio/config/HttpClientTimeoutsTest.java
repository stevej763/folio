package app.folio.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.HttpClientSettings;

import app.folio.IntegrationTest;

/** Outbound calls must give up eventually: a hung provider would otherwise block its runs for good. */
class HttpClientTimeoutsTest extends IntegrationTest {

    @Autowired
    HttpClientSettings settings;

    @Test
    void outboundClientsHaveConnectAndReadTimeouts() {
        assertThat(settings.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(settings.readTimeout()).isEqualTo(Duration.ofSeconds(30));
    }
}
