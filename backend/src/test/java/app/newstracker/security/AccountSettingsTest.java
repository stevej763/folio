package app.newstracker.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class AccountSettingsTest {

    @Test
    void refusesToStartWithoutADefaultPassword() {
        assertThatThrownBy(() -> AccountService.requireSettings(props("admin", null)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("APP_DEFAULT_PASSWORD is not set");
        assertThatThrownBy(() -> AccountService.requireSettings(props("admin", "  ")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("APP_DEFAULT_PASSWORD is not set");
    }

    @Test
    void refusesToStartWithoutAUsername() {
        assertThatThrownBy(() -> AccountService.requireSettings(props("", "long-enough-key")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("APP_USERNAME");
    }

    @Test
    void startsWhenConfigured() {
        // The default password only unlocks first-time set-up, so a short one is accepted.
        assertThatCode(() -> AccountService.requireSettings(props("admin", "admin"))).doesNotThrowAnyException();
    }

    private static AuthProperties props(String username, String defaultPassword) {
        return new AuthProperties(username, defaultPassword, 10, 5, Duration.ofMinutes(15));
    }
}
