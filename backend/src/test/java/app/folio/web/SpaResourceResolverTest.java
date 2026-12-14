package app.folio.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import app.folio.web.SpaWebConfig.SpaResourceResolver;

/**
 * The request handler already refuses ".." paths; the resolver checks too, so a path that slips past
 * can't serve files from outside /static (here, the test config on the classpath root).
 */
class SpaResourceResolverTest {

    private final SpaResourceResolver resolver = new SpaResourceResolver();
    private final Resource location = new ClassPathResource("/static/");

    @Test
    void servesFilesUnderStatic() throws Exception {
        assertThat(resolver.getResource("index.html", location)).isNotNull()
                .satisfies(r -> assertThat(r.getFilename()).isEqualTo("index.html"));
    }

    @Test
    void neverServesAFileOutsideStatic() throws Exception {
        assertThat(new ClassPathResource("/application-test.yaml").exists()).as("traversal target").isTrue();
        assertThat(resolver.getResource("../application-test.yaml", location)).isNull();
    }

    @Test
    void unknownClientRoutesGetTheAppShell() throws Exception {
        assertThat(resolver.getResource("company/VOD.L", location)).isNotNull()
                .satisfies(r -> assertThat(r.getFilename()).isEqualTo("index.html"));
        assertThat(resolver.getResource("assets/missing.js", location)).isNull();
        assertThat(resolver.getResource("api/nope", location)).isNull();
    }
}
