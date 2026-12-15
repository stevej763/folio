package app.folio.triage;

import java.util.List;

/** Published after a sweep: the articles it judged, some of which may now sit under an earlier report. */
public record ArticlesTriaged(List<Long> articleIds) {
}
