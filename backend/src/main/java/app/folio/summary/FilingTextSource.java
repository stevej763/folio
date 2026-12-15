package app.folio.summary;

import java.util.Optional;

import app.folio.filing.Filing;

/** Gets a filing's words, for one source. Only RNS has one; add another to summarise more sources. */
public interface FilingTextSource {

    Filing.Source source();

    /** The plain text of the document at {@code url}, or empty if it has none worth summarising. */
    Optional<String> text(String url);
}
