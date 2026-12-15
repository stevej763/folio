package app.folio.summary;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Optional;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import app.folio.fca.FcaNsmClient;
import app.folio.filing.Filing;

/** RNS announcements: HTML artefacts from the National Storage Mechanism. PDFs are left alone. */
@Component
public class RnsTextSource implements FilingTextSource {

    /** Less than this is a cover note or an empty page. */
    private static final int MIN_CHARS = 200;

    private final FcaNsmClient nsm;

    public RnsTextSource(FcaNsmClient nsm) {
        this.nsm = nsm;
    }

    @Override
    public Filing.Source source() {
        return Filing.Source.FCA_NSM;
    }

    @Override
    public Optional<String> text(String url) {
        if (url.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return Optional.empty();
        }
        byte[] body = nsm.artefact(url);
        if (body.length >= 5 && new String(body, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")) {
            return Optional.empty();
        }
        String text = plainText(body, url);
        return text.length() < MIN_CHARS ? Optional.empty() : Optional.of(text);
    }

    /** One line per paragraph or table row, with cells separated by spaces. */
    static String plainText(byte[] html, String url) {
        Document document;
        try {
            // A null charset lets jsoup take it from the page's own meta tag.
            document = Jsoup.parse(new ByteArrayInputStream(html), null, url);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        document.select("script, style, title").remove();
        for (Element block : document.body().select("p, div, tr, li, h1, h2, h3, h4, table, br")) {
            block.before("\n");
        }
        document.body().select("td, th").forEach(cell -> cell.appendText(" "));
        return document.body().wholeText()
                .replaceAll("[ \\t\\u00a0]+", " ")
                .replaceAll("\\s*\\n\\s*", "\n")
                .strip();
    }
}
