package app.newstracker.security;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Slows down password guessing: after too many failed logins from one address within the lockout
 * window, further attempts from it are refused until the window passes.
 */
@Component
public class LoginAttemptGuard {

    private final AuthProperties props;
    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptGuard(AuthProperties props) {
        this(props, Clock.systemUTC());
    }

    LoginAttemptGuard(AuthProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    private record Attempts(int failures, Instant windowStart) {
    }

    public boolean isLocked(String address) {
        Attempts a = attempts.get(address);
        if (a == null) {
            return false;
        }
        if (expired(a)) {
            attempts.remove(address, a);
            return false;
        }
        return a.failures() >= props.maxFailedAttempts();
    }

    public void recordFailure(String address) {
        attempts.compute(address, (key, a) -> a == null || expired(a)
                ? new Attempts(1, clock.instant())
                : new Attempts(a.failures() + 1, a.windowStart()));
    }

    public void recordSuccess(String address) {
        attempts.remove(address);
    }

    private boolean expired(Attempts a) {
        return clock.instant().isAfter(a.windowStart().plus(props.lockout()));
    }
}
