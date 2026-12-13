package app.newstracker.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import app.newstracker.IntegrationTest;
import jakarta.servlet.http.Cookie;

class SecurityTest extends IntegrationTest {

    private static final String PASSWORD = "correct horse battery";

    @DynamicPropertySource
    static void enableLogin(DynamicPropertyRegistry registry) {
        registry.add("app.auth.enabled", () -> "true");
        registry.add("app.auth.username", () -> "me");
        // Quoted, as it would be in .env, to check the quotes are stripped.
        registry.add("app.auth.password-hash", () -> "'" + new BCryptPasswordEncoder(4).encode(PASSWORD) + "'");
    }

    @Autowired
    MockMvc mvc;

    @Test
    void dataNeedsASessionButHealthAndTheAppShellDoNot() throws Exception {
        mvc.perform(get("/api/watchlist")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/feed/stream")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/company/VOD.L")).andExpect(status().isOk());
    }

    @Test
    void spaLoginFlowWithCsrfCookieAndHeader() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Cookie xsrf = xsrfCookie(session);

        // Without the CSRF header the login is refused outright.
        mvc.perform(login(session, "me", PASSWORD, null, "10.0.0.1")).andExpect(status().isForbidden());
        mvc.perform(login(session, "me", "wrong password", xsrf, "10.0.0.1")).andExpect(status().isUnauthorized());

        MvcResult ok = mvc.perform(login(session, "me", PASSWORD, xsrf, "10.0.0.1"))
                .andExpect(status().isNoContent()).andReturn();
        MockHttpSession loggedIn = (MockHttpSession) ok.getRequest().getSession();

        mvc.perform(get("/api/auth/me").session(loggedIn))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authEnabled").value(true))
                .andExpect(jsonPath("$.username").value("me"));
        mvc.perform(get("/api/watchlist").session(loggedIn)).andExpect(status().isOk());

        Cookie freshXsrf = xsrfCookie(loggedIn);
        mvc.perform(post("/api/auth/logout").session(loggedIn).cookie(freshXsrf).header("X-XSRF-TOKEN", freshXsrf.getValue()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/watchlist").session(loggedIn)).andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedFailuresLockOutTheAddress() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Cookie xsrf = xsrfCookie(session);
        for (int i = 0; i < 5; i++) {
            mvc.perform(login(session, "me", "guess " + i, xsrf, "10.0.0.66")).andExpect(status().isUnauthorized());
        }
        // Even the right password is refused while locked out...
        mvc.perform(login(session, "me", PASSWORD, xsrf, "10.0.0.66")).andExpect(status().isTooManyRequests());
        // ...but only for that address.
        mvc.perform(login(new MockHttpSession(), "me", PASSWORD, xsrfCookie(new MockHttpSession()), "10.0.0.67"))
                .andExpect(status().isNoContent());
    }

    /** The SPA reads XSRF-TOKEN from a cookie set on any response, then echoes it in a header. */
    private Cookie xsrfCookie(MockHttpSession session) throws Exception {
        Cookie cookie = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).as("XSRF-TOKEN cookie").isNotNull();
        assertThat(cookie.isHttpOnly()).isFalse();
        return cookie;
    }

    private static MockHttpServletRequestBuilder login(MockHttpSession session, String user, String password,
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
