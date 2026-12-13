package app.newstracker;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

import jakarta.servlet.http.Cookie;

/**
 * Sends a CSRF token the way the SPA does: the XSRF-TOKEN cookie plus a matching X-XSRF-TOKEN header,
 * so requests go through the real CSRF check. (Spring Security's csrf() test helper is avoided because
 * it swaps the CSRF filter's token repository in the shared context, which leaks into other tests.)
 */
public final class TestCsrf {

    private static final String TOKEN = "test-csrf-token";

    private TestCsrf() {
    }

    public static RequestPostProcessor csrf() {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", TOKEN));
            request.addHeader("X-XSRF-TOKEN", TOKEN);
            return request;
        };
    }
}
