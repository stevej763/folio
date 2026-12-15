package app.folio.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import app.folio.IntegrationTest;
import jakarta.servlet.http.Cookie;

class SecurityTest extends IntegrationTest {

    /** APP_DEFAULT_PASSWORD in application-test.yaml. */
    private static final String DEFAULT = "setup-key-123";
    private static final String NEW_PASSWORD = "correct horse battery";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    /** Every test starts from first start: no password stored yet. */
    @BeforeEach
    void firstRun() {
        jdbc.update("update app_user set password_hash = null, password_changed_at = null");
    }

    @Test
    void accountIsCreatedOnStartupWithoutAPassword() {
        assertThat(jdbc.queryForObject("select username from app_user", String.class)).isEqualTo("me");
        assertThat(jdbc.queryForObject("select count(*) from app_user where password_hash is null", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void dataNeedsASessionButHealthAndTheAppShellDoNot() throws Exception {
        mvc.perform(get("/api/watchlist")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/feed/stream")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mvc.perform(get("/company/VOD.L")).andExpect(status().isOk());
    }

    @Test
    void metricsAreOpenOnlyOnASeparateManagementPort() {
        var separate = SecurityConfig.metricsScrape(9091, 8080);
        assertThat(separate.matches(request(9091, "/actuator/prometheus"))).isTrue();
        assertThat(separate.matches(request(8080, "/actuator/prometheus"))).isFalse();
        assertThat(separate.matches(request(9091, "/actuator/info"))).isFalse();
        assertThat(SecurityConfig.metricsScrape(-1, 8080).matches(request(8080, "/actuator/prometheus"))).isFalse();
        assertThat(SecurityConfig.metricsScrape(8080, 8080).matches(request(8080, "/actuator/prometheus"))).isFalse();
    }

    private static MockHttpServletRequest request(int localPort, String uri) {
        var request = new MockHttpServletRequest("GET", uri);
        request.setLocalPort(localPort);
        return request;
    }

    @Test
    void pagesAndApiCarryAStrictContentSecurityPolicy() throws Exception {
        mvc.perform(get("/company/VOD.L"))
                .andExpect(header().string("Content-Security-Policy", SecurityConfig.CONTENT_SECURITY_POLICY))
                .andExpect(header().string("X-Frame-Options", "DENY"));
        mvc.perform(get("/api/auth/me"))
                .andExpect(header().string("Content-Security-Policy", SecurityConfig.CONTENT_SECURITY_POLICY));
        assertThat(SecurityConfig.CONTENT_SECURITY_POLICY)
                .contains("script-src 'self'", "frame-ancestors 'none'", "object-src 'none'")
                .doesNotContain("unsafe-inline", "unsafe-eval");
    }

    @Test
    void defaultPasswordOnlyAllowsChoosingARealOne() throws Exception {
        MockHttpSession session = login("me", DEFAULT, "10.0.0.1", 204);

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.username").value("me"))
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));
        mvc.perform(get("/api/watchlist").session(session)).andExpect(status().isForbidden());

        mvc.perform(changePassword(session, "wrong", NEW_PASSWORD)).andExpect(status().isBadRequest());
        mvc.perform(changePassword(session, DEFAULT, "short")).andExpect(status().isBadRequest());
        mvc.perform(changePassword(session, DEFAULT, DEFAULT)).andExpect(status().isBadRequest());
        mvc.perform(changePassword(session, DEFAULT, "me-and-my-password")).andExpect(status().isBadRequest());

        MvcResult changed = mvc.perform(changePassword(session, DEFAULT, NEW_PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(false))
                .andReturn();
        // Same browser session, upgraded in place: no second sign-in needed.
        MockHttpSession upgraded = (MockHttpSession) changed.getRequest().getSession();
        mvc.perform(get("/api/watchlist").session(upgraded)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(upgraded)).andExpect(jsonPath("$.passwordChangeRequired").value(false));

        assertThat(jdbc.queryForObject("select password_hash from app_user", String.class)).startsWith("$2");
        login("me", DEFAULT, "10.0.0.1", 401);
        MockHttpSession fresh = login("me", NEW_PASSWORD, "10.0.0.1", 204);
        mvc.perform(get("/api/watchlist").session(fresh)).andExpect(status().isOk());
    }

    @Test
    void changingThePasswordEndsEveryOtherSession() throws Exception {
        MockHttpSession setUp = login("me", DEFAULT, "10.0.0.4", 204);
        MockHttpSession upgraded = (MockHttpSession) mvc.perform(changePassword(setUp, DEFAULT, NEW_PASSWORD))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
        MockHttpSession laptop = login("me", NEW_PASSWORD, "10.0.0.4", 204);
        MockHttpSession phone = login("me", NEW_PASSWORD, "10.0.0.5", 204);
        mvc.perform(get("/api/watchlist").session(phone)).andExpect(status().isOk());

        MockHttpSession changedOnLaptop = (MockHttpSession) mvc.perform(
                        changePassword(laptop, NEW_PASSWORD, "another long password"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();

        mvc.perform(get("/api/watchlist").session(changedOnLaptop)).andExpect(status().isOk());
        mvc.perform(get("/api/watchlist").session(phone)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/watchlist").session(upgraded)).andExpect(status().isUnauthorized());
        // The phone signs in again with the new password.
        MockHttpSession phoneAgain = login("me", "another long password", "10.0.0.5", 204);
        mvc.perform(get("/api/watchlist").session(phoneAgain)).andExpect(status().isOk());
    }

    @Test
    void loginNeedsTheCsrfHeaderAndLogoutEndsTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Cookie xsrf = xsrfCookie(session);
        mvc.perform(loginRequest(session, "me", DEFAULT, null, "10.0.0.3")).andExpect(status().isForbidden());

        MockHttpSession loggedIn = login("me", DEFAULT, "10.0.0.3", 204);
        mvc.perform(changePassword(loggedIn, DEFAULT, NEW_PASSWORD)).andExpect(status().isOk());
        MockHttpSession full = login("me", NEW_PASSWORD, "10.0.0.3", 204);
        Cookie fresh = xsrfCookie(full);
        mvc.perform(post("/api/auth/logout").session(full).cookie(fresh).header("X-XSRF-TOKEN", fresh.getValue()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/watchlist").session(full)).andExpect(status().isUnauthorized());
        assertThat(xsrf).isNotNull();
    }

    @Test
    void repeatedFailuresLockOutTheAddress() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("me", "guess " + i, "10.0.0.66", 401);
        }
        // Even the right password is refused while locked out...
        login("me", DEFAULT, "10.0.0.66", 429);
        // ...but only for that address.
        login("me", DEFAULT, "10.0.0.67", 204);
    }

    /** Signs in the way the SPA does and returns the resulting session. */
    private MockHttpSession login(String user, String password, String address, int expectedStatus) throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult result = mvc.perform(loginRequest(session, user, password, xsrfCookie(session), address))
                .andExpect(status().is(expectedStatus)).andReturn();
        return (MockHttpSession) result.getRequest().getSession();
    }

    private MockHttpServletRequestBuilder changePassword(MockHttpSession session, String current, String next)
            throws Exception {
        Cookie xsrf = xsrfCookie(session);
        return post("/api/auth/password").session(session)
                .cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next))
                .with(r -> {
                    r.setRemoteAddr("10.0.1.1");
                    return r;
                });
    }

    /** The SPA reads XSRF-TOKEN from a cookie set on any response, then echoes it in a header. */
    private Cookie xsrfCookie(MockHttpSession session) throws Exception {
        Cookie cookie = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).as("XSRF-TOKEN cookie").isNotNull();
        assertThat(cookie.isHttpOnly()).isFalse();
        return cookie;
    }

    private static MockHttpServletRequestBuilder loginRequest(MockHttpSession session, String user, String password,
                                                              Cookie xsrf, String address) {
        MockHttpServletRequestBuilder request = post("/api/auth/login").session(session)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", user)
                .param("password", password)
                .with(r -> {
                    r.setRemoteAddr(address);
                    return r;
                });
        if (xsrf != null) {
            request.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
        }
        return request;
    }
}
