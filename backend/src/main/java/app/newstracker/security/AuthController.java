package app.newstracker.security;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    public record Me(String username) {
    }

    /** Who is logged in; 401 without a session. */
    @GetMapping("/api/auth/me")
    public ResponseEntity<Me> me(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(new Me(principal.getName()));
    }
}
