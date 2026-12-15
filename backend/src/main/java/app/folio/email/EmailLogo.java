package app.folio.email;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;

import org.springframework.core.io.ClassPathResource;

/**
 * The app's mark and name at the top of every email. The mark is a PNG (mail clients don't render SVG) attached
 * to the message and referenced by content id, as Gmail drops {@code data:} images. It's a copy of
 * frontend/public/favicon.svg at 96 px, shown at 32.
 */
final class EmailLogo {

    static final String CONTENT_ID = "folio-logo";
    static final String CONTENT_TYPE = "image/png";
    static final ClassPathResource IMAGE = new ClassPathResource("email/logo.png");

    /** A table row. The mark's alt text is empty: the name beside it says the same. */
    static final String ROW = "<tr><td style=\"padding-bottom:20px\">"
            + "<img src=\"cid:" + CONTENT_ID + "\" width=\"32\" height=\"32\" alt=\"\" "
            + "style=\"vertical-align:middle;border:0\">"
            + "<span style=\"font-size:18px;font-weight:600;vertical-align:middle;padding-left:10px\">Folio</span>"
            + "</td></tr>";

    private EmailLogo() {
    }

    /** The HTML for showing outside a mail client (previews), where there's no attachment to reference. */
    static String embed(String html) {
        try {
            return html.replace("cid:" + CONTENT_ID, "data:" + CONTENT_TYPE + ";base64,"
                    + Base64.getEncoder().encodeToString(IMAGE.getContentAsByteArray()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
