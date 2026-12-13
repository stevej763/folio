package app.newstracker.security;

import java.io.IOException;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Single-user session login for the SPA. API calls without a session get 401 (the SPA then shows its
 * login page) rather than a redirect. The page shell and assets are public; all data is under /api.
 * CSRF uses the SPA pattern: token in the XSRF-TOKEN cookie, echoed in the X-XSRF-TOKEN header.
 */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    static final String LOGIN_URL = "/api/auth/login";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthProperties auth, LoginAttemptGuard guard)
            throws Exception {
        http.headers(h -> h.frameOptions(f -> f.deny()));
        if (!auth.enabled()) {
            return http.authorizeHttpRequests(a -> a.anyRequest().permitAll())
                    .csrf(c -> c.disable())
                    .build();
        }
        return http
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/auth/**", "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/**", "/actuator/**").authenticated()
                        .anyRequest().permitAll())
                .csrf(c -> c.spa())
                .addFilterAfter(new CsrfCookieFilter(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new LoginLockoutFilter(guard), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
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

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(AuthProperties auth) {
        if (!auth.enabled()) {
            return new InMemoryUserDetailsManager();
        }
        String hash = auth.cleanPasswordHash();
        if (auth.username() == null || auth.username().isBlank() || hash == null || !hash.startsWith("$2")) {
            throw new IllegalStateException("Login is enabled but APP_USERNAME / APP_PASSWORD_HASH are not set. "
                    + "Create a hash with `java -jar app.jar hash-password` (or in Docker: "
                    + "`docker compose -f compose.prod.yaml run --rm -it app hash-password`), "
                    + "or set APP_AUTH_ENABLED=false.");
        }
        return new InMemoryUserDetailsManager(User.withUsername(auth.username()).password(hash).roles("USER").build());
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
