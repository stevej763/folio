package app.newstracker.ingest;

import java.util.List;

/** Published after new SEC filings are committed. */
public record FilingsIngested(List<Long> filingIds) {
}
