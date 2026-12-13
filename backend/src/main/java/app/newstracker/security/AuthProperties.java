package app.newstracker.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Single-user login. The password is stored only as a bcrypt hash; generate one with
 * {@code java -jar app.jar hash-password}. Login can be switched off for a trusted local setup.
 */
@ConfigurationProperties("app.auth")
public record AuthProperties(boolean enabled,
                             String username,
                             String passwordHash,
                             int maxFailedAttempts,
                             Duration lockout) {

    /** Strips quotes that .env files often need around a hash (it contains '$'). */
    public String cleanPasswordHash() {
        return passwordHash == null ? null : passwordHash.trim().replaceAll("^['\"]|['\"]$", "");
    }
}
