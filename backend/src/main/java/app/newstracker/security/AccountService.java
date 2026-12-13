package app.newstracker.security;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * The single user account. While no password is stored (first start), the configured default password
 * signs in with only the {@link #PASSWORD_CHANGE} authority, which allows nothing but setting a real
 * password. Once one is stored, only it signs in; the default no longer works.
 */
@Service
public class AccountService implements UserDetailsService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    /** Full access. */
    public static final String USER = "ROLE_USER";
    /** Signed in with the default password: may only set a real one. */
    public static final String PASSWORD_CHANGE = "ROLE_PASSWORD_CHANGE";

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final AuthProperties props;
    /** The default password, hashed once so it can be checked like a stored one. */
    private final String defaultPasswordHash;

    public AccountService(AppUserRepository users, PasswordEncoder encoder, AuthProperties props) {
        requireSettings(props);
        this.users = users;
        this.encoder = encoder;
        this.props = props;
        this.defaultPasswordHash = encoder.encode(props.defaultPassword());
    }

    /** Fails startup unless the user has configured the login. */
    static void requireSettings(AuthProperties props) {
        if (props.username() == null || props.username().isBlank()) {
            throw new IllegalStateException("APP_USERNAME is not set. Set it in .env: it is the username you "
                    + "sign in with.");
        }
        String key = props.defaultPassword();
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("APP_DEFAULT_PASSWORD is not set. Set it in .env: on first start it "
                    + "gets you past the login screen so you can choose your real password.");
        }
    }

    /** Creates the account on first start (without a password), and keeps its username in line with APP_USERNAME. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void ensureAccount() {
        AppUser user = users.findFirstByOrderByIdAsc().orElseGet(() -> users.save(new AppUser(props.username())));
        if (!user.getUsername().equals(props.username())) {
            user.setUsername(props.username());
        }
        if (!user.hasPassword()) {
            log.warn("No password set yet: sign in as '{}' with APP_DEFAULT_PASSWORD and choose your password.",
                    props.username());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        AppUser user = users.findFirstByOrderByIdAsc()
                .filter(u -> u.getUsername().equals(username))
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
        return User.withUsername(user.getUsername())
                .password(user.hasPassword() ? user.getPasswordHash() : defaultPasswordHash)
                .authorities(user.hasPassword() ? USER : PASSWORD_CHANGE)
                .build();
    }

    /** Checks the current password and stores a new one. Returns the authorities the session now has. */
    @Transactional
    public List<GrantedAuthority> changePassword(String username, String currentPassword, String newPassword) {
        AppUser user = users.findFirstByOrderByIdAsc()
                .filter(u -> u.getUsername().equals(username))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        String currentHash = user.hasPassword() ? user.getPasswordHash() : defaultPasswordHash;
        if (currentPassword == null || !encoder.matches(currentPassword, currentHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is wrong.");
        }
        validate(newPassword, username);
        user.setPassword(encoder.encode(newPassword), Instant.now());
        log.info("Password set for '{}'", username);
        return List.of(new SimpleGrantedAuthority(USER));
    }

    private void validate(String password, String username) {
        if (password == null || password.length() < props.minPasswordLength()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The new password must be at least " + props.minPasswordLength() + " characters.");
        }
        if (password.equals(props.defaultPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The new password can't be the default password.");
        }
        if (password.toLowerCase(Locale.ROOT).contains(username.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The new password can't contain the username.");
        }
    }
}
