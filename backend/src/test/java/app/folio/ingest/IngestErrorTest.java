package app.folio.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

class IngestErrorTest {

    @Test
    void ioErrorsKeepTheUrlButNotItsQueryString() {
        var e = new ResourceAccessException("I/O error on GET request for "
                + "\"https://api.marketaux.com/v1/news/all?symbols=AAPL&api_token=SECRET123\": Read timed out",
                new IOException("Read timed out"));

        String message = IngestService.describe(e);

        assertThat(message)
                .isEqualTo("ResourceAccessException: I/O error on GET request for "
                        + "\"https://api.marketaux.com/v1/news/all\": Read timed out")
                .doesNotContain("SECRET123");
    }

    @Test
    void everyUrlInTheMessageIsCut() {
        assertThat(IngestService.withoutQueryStrings(
                "first https://content.guardianapis.com/search?q=x&api-key=K1 then http://a.example/b#frag?api-key=K2 end"))
                .isEqualTo("first https://content.guardianapis.com/search then http://a.example/b end");
    }

    @Test
    void messagesWithoutUrlsAreUnchanged() {
        assertThat(IngestService.describe(new IllegalStateException("Yahoo said 429?")))
                .isEqualTo("IllegalStateException: Yahoo said 429?");
        assertThat(IngestService.withoutQueryStrings(null)).isNull();
    }

    @Test
    void httpErrorsShowOnlyTheStatus() {
        assertThat(IngestService.describe(HttpServerErrorException.create(HttpStatus.BAD_GATEWAY, "Bad Gateway",
                null, "<html>?api_token=x</html>".getBytes(), null)))
                .isEqualTo("HTTP 502 Bad Gateway");
    }
}
