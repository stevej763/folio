package app.newstracker.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Single-user login, always on. {@code defaultPassword} has no built-in value: it must be set
 * (APP_DEFAULT_PASSWORD) or the application refuses to start. It only gets past the login screen while
 * no password has been stored, so that one can be set.
 */
@ConfigurationProperties("app.auth")
public record AuthProperties(String username,
                             String defaultPassword,
                             int minPasswordLength,
                             int maxFailedAttempts,
                             Duration lockout) {
}
