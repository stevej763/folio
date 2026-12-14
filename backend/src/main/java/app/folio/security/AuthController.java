package app.folio.security;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
public class AuthController {

    private final AccountService accounts;
    private final LoginAttemptGuard guard;
    private final SessionRegistry sessions;
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(AccountService accounts, LoginAttemptGuard guard, SessionRegistry sessions) {
        this.accounts = accounts;
        this.guard = guard;
        this.sessions = sessions;
    }

    public record Me(String username, boolean passwordChangeRequired) {
    }

    public record PasswordChange(String currentPassword, String newPassword) {
    }

    /** Who is logged in, and whether they must replace the default password; 401 without a session. */
    @GetMapping("/api/auth/me")
    public ResponseEntity<Me> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || !hasAuthority(authentication, AccountService.USER)
                && !hasAuthority(authentication, AccountService.PASSWORD_CHANGE)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(new Me(authentication.getName(),
                !hasAuthority(authentication, AccountService.USER)));
    }

    /**
     * Sets a new password. The session is upgraded to full access straight away (with a new session id),
     * so no second sign-in is needed after replacing the default password. Every other session is ended:
     * whoever knew the old password has to sign in again.
     */
    @PostMapping("/api/auth/password")
    public ResponseEntity<Me> changePassword(@RequestBody PasswordChange change, Authentication authentication,
                                             HttpServletRequest request, HttpServletResponse response) {
        String address = request.getRemoteAddr();
        if (guard.isLocked(address)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Try again later.");
        }
        List<GrantedAuthority> authorities;
        try {
            authorities = accounts.changePassword(authentication.getName(), change.currentPassword(), change.newPassword());
        } catch (ResponseStatusException e) {
            if ("Current password is wrong.".equals(e.getReason())) {
                guard.recordFailure(address);
            }
            throw e;
        }

        String oldSessionId = request.getSession().getId();
        endOtherSessions(oldSessionId);
        String newSessionId = request.changeSessionId();
        // The container normally reports the new id to the registry; doing it here too keeps this session
        // tracked, so a later password change elsewhere ends it.
        sessions.removeSessionInformation(oldSessionId);
        sessions.registerNewSession(newSessionId, authentication.getName());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(authentication.getName(), null, authorities));
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return ResponseEntity.ok(new Me(authentication.getName(), false));
    }

    /** Ends every signed-in session but this one; their next request gets 401. */
    private void endOtherSessions(String currentSessionId) {
        for (Object principal : sessions.getAllPrincipals()) {
            sessions.getAllSessions(principal, false).stream()
                    .filter(s -> !s.getSessionId().equals(currentSessionId))
                    .forEach(SessionInformation::expireNow);
        }
    }

    private static boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(authority));
    }
}
