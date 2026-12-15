package app.folio.ingest;

import java.util.List;

/** Published after new filings, from any source, are committed. */
public record FilingsIngested(List<Long> filingIds) {
}
