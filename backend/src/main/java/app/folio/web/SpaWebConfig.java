package app.folio.web;

import java.io.IOException;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the bundled frontend from classpath:/static and falls back to index.html
 * for client-side routes (e.g. /watchlist, /company/VOD.L), so deep links and refreshes work.
 * API, actuator and built-asset paths are never rewritten, so those still 404 when missing.
 */
@Configuration
public class SpaWebConfig implements WebMvcConfigurer {

    private static final Resource INDEX = new ClassPathResource("/static/index.html");

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new SpaResourceResolver());
    }

    /** Built files as they are; any other path that isn't API, actuator or an asset gets index.html. */
    static final class SpaResourceResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            Resource requested = location.createRelative(resourcePath);
            if (requested.exists() && requested.isReadable()) {
                // The check the default resolver makes: never serve a file from outside /static.
                return checkResource(requested, location) ? requested : null;
            }
            if (isBackendPath(resourcePath) || resourcePath.startsWith("assets/") || !INDEX.exists()) {
                return null;
            }
            return INDEX;
        }
    }

    private static boolean isBackendPath(String path) {
        return path.startsWith("api/") || path.equals("api") || path.startsWith("actuator");
    }
}
