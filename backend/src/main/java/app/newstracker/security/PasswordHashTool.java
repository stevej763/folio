package app.newstracker.security;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * {@code java -jar app.jar hash-password}: prompts for a password (without echo when run in a
 * terminal) and prints the APP_PASSWORD_HASH line for .env. Runs without starting the application.
 */
public final class PasswordHashTool {

    public static final String COMMAND = "hash-password";
    private static final int MIN_LENGTH = 10;

    private PasswordHashTool() {
    }

    public static void run() throws IOException {
        String password = read();
        if (password == null || password.length() < MIN_LENGTH) {
            System.err.println("Password must be at least " + MIN_LENGTH + " characters.");
            System.exit(1);
        }
        String hash = new BCryptPasswordEncoder(12).encode(password);
        // Single quotes stop Docker Compose from treating the '$' signs in the hash as variables.
        System.out.println("APP_PASSWORD_HASH='" + hash + "'");
    }

    private static String read() throws IOException {
        Console console = System.console();
        if (console != null) {
            char[] first = console.readPassword("Password: ");
            char[] second = console.readPassword("Repeat password: ");
            if (first == null || second == null || !new String(first).equals(new String(second))) {
                System.err.println("Passwords do not match.");
                System.exit(1);
            }
            return new String(first);
        }
        return new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();
    }
}
