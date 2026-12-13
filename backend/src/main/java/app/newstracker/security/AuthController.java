package app.newstracker.security;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    private final AuthProperties auth;

    public AuthController(AuthProperties auth) {
        this.auth = auth;
    }

    public record Me(boolean authEnabled, String username) {
    }

    /** Who is logged in; 401 when login is required and there is no session. */
    @GetMapping("/api/auth/me")
    public ResponseEntity<Me> me(Principal principal) {
        if (!auth.enabled()) {
            return ResponseEntity.ok(new Me(false, null));
        }
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(new Me(true, principal.getName()));
    }
}
