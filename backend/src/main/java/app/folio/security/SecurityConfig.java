package app.folio.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Single-user session login for the SPA. API calls without a session get 401 (the SPA then shows its
 * login page) rather than a redirect; a session signed in with the default password gets 403 on data
 * until it sets a real password. The page shell and assets are public; all data is under /api.
 * CSRF uses the SPA pattern: token in the XSRF-TOKEN cookie, echoed in the X-XSRF-TOKEN header.
 */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    static final String LOGIN_URL = "/api/auth/login";
    static final String METRICS_URL = "/actuator/prometheus";

    /**
     * Scripts, styles, fonts and API calls come only from this app. Images may also be https (company logos
     * come from the data providers). No plugins, framing, or forms posting elsewhere.
     */
    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self'",
            "img-src 'self' data: https:",
            "font-src 'self' data:",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthProperties auth, LoginAttemptGuard guard,
                                            SessionRegistry sessions,
                                            @Value("${management.server.port:-1}") int managementPort,
                                            @Value("${server.port:8080}") int serverPort) throws Exception {
        return http
                .headers(h -> h.frameOptions(f -> f.deny())
                        .contentSecurityPolicy(c -> c.policyDirectives(CONTENT_SECURITY_POLICY)))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(metricsScrape(managementPort, serverPort)).permitAll()
                        .requestMatchers("/api/auth/password").authenticated()
                        .requestMatchers("/api/auth/**", "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/**", "/actuator/**").hasAuthority(AccountService.USER)
                        .anyRequest().permitAll())
                .csrf(c -> c.spa())
                .addFilterAfter(new CsrfCookieFilter(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new LoginLockoutFilter(guard), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                // Sessions are tracked (no limit on how many) so a password change can end the others.
                // A request on an ended session gets 401, like one with no session, and the SPA signs in again.
                .sessionManagement(s -> s.maximumSessions(-1)
                        .sessionRegistry(sessions)
                        .expiredSessionStrategy(event -> event.getResponse().setStatus(HttpStatus.UNAUTHORIZED.value())))
                .formLogin(f -> f
                        .loginProcessingUrl(LOGIN_URL)
                        .successHandler((req, res, a) -> {
                            guard.recordSuccess(req.getRemoteAddr());
                            res.setStatus(HttpStatus.NO_CONTENT.value());
                        })
                        .failureHandler((req, res, e) -> {
                            guard.recordFailure(req.getRemoteAddr());
                            res.setStatus(HttpStatus.UNAUTHORIZED.value());
                        }))
                .logout(l -> l.logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .build();
    }

    /**
     * Prometheus can't sign in, so the metrics are open on a separate management port (which the proxy
     * never forwards to). When actuator shares the app's port they need a session like everything else.
     */
    static RequestMatcher metricsScrape(int managementPort, int serverPort) {
        boolean separate = managementPort > 0 && managementPort != serverPort;
        return request -> separate && request.getLocalPort() == managementPort
                && METRICS_URL.equals(request.getRequestURI());
    }

    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Tells the session registry when sessions end or change id, so it neither leaks nor goes stale. */
    @Bean
    static HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Makes sure the XSRF-TOKEN cookie is issued on every response, so the SPA always has one. */
    static final class CsrfCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            if (token != null) {
                token.getToken();
            }
            chain.doFilter(request, response);
        }
    }

    /** Refuses login attempts from an address that has failed too often recently. */
    static final class LoginLockoutFilter extends OncePerRequestFilter {
        private final LoginAttemptGuard guard;

        LoginLockoutFilter(LoginAttemptGuard guard) {
            this.guard = guard;
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return !("POST".equals(request.getMethod()) && LOGIN_URL.equals(request.getRequestURI()));
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (guard.isLocked(request.getRemoteAddr())) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
