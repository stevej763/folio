package app.folio.email;

import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Whether SMTP is set up: SMTP_HOST ({@code spring.mail.host}) and a sender address. Without them the daily
 * email is simply off and the Account page says so; it isn't an error.
 */
@Component
public class MailConfiguration {

    private final ObjectProvider<JavaMailSender> sender;
    private final boolean hostSet;
    private final String from;
    private final String appUrl;

    public MailConfiguration(ObjectProvider<JavaMailSender> sender,
                             @Value("${spring.mail.host:}") String host,
                             @Value("${app.email.from:}") String from,
                             @Value("${spring.mail.username:}") String username,
                             @Value("${app.email.app-url:}") String appUrl) {
        this.sender = sender;
        this.hostSet = !host.isBlank();
        this.from = !from.isBlank() ? from.trim() : username.isBlank() ? null : username.trim();
        this.appUrl = appUrl.isBlank() ? null : appUrl.trim().replaceAll("/+$", "");
    }

    public boolean isConfigured() {
        return hostSet && from != null && sender.getIfAvailable() != null;
    }

    public Optional<JavaMailSender> sender() {
        return isConfigured() ? Optional.of(sender.getObject()) : Optional.empty();
    }

    /** MAIL_FROM, or the SMTP username when that is unset; null when neither is. */
    public String from() {
        return from;
    }

    /** APP_URL without a trailing slash, for the email's "Open Folio" link; null when unset. */
    public String appUrl() {
        return appUrl;
    }
}
