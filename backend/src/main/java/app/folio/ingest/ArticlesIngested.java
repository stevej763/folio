package app.folio.ingest;

import java.util.List;

/** Published after new articles are committed (drives the live ticker). */
public record ArticlesIngested(List<Long> articleIds) {
}
