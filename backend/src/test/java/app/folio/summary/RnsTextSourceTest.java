package app.folio.summary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import app.folio.fca.FcaNsmClient;

class RnsTextSourceTest {

    private static final String URL = "https://fca.test/artefacts/NSM/RNS/a.html";

    private final FcaNsmClient nsm = mock(FcaNsmClient.class);
    private final RnsTextSource source = new RnsTextSource(nsm);

    private void serve(String body) {
        when(nsm.artefact(URL)).thenReturn(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void keepsParagraphsAndTableRowsApartAndDropsScripts() {
        String filler = "Revenue rose in the half year. ".repeat(10).strip();
        serve("<html><head><title>T</title><style>p{}</style></head><body><script>x()</script><p>" + filler
                + "</p><table><tr><td>Revenue</td><td>£10m</td></tr><tr><td>Profit</td><td>£2m</td></tr></table>"
                + "</body></html>");

        assertThat(source.text(URL)).hasValue(filler + "\nRevenue £10m\nProfit £2m");
    }

    @Test
    void hasNoTextForShortPagesOrPdfs() {
        serve("<p>See attached.</p>");
        assertThat(source.text(URL)).isEmpty();
        serve("%PDF-1.7 " + "x".repeat(500));
        assertThat(source.text(URL)).isEmpty();
    }

    @Test
    void doesNotDownloadPdfLinks() {
        assertThat(source.text("https://fca.test/artefacts/a.PDF")).isEmpty();
        verifyNoInteractions(nsm);
    }
}
